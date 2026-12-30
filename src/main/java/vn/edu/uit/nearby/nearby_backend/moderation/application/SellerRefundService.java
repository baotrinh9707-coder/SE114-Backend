package vn.edu.uit.nearby.nearby_backend.moderation.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.nearby.nearby_backend.identity.AccountDeletionBlocker;
import vn.edu.uit.nearby.nearby_backend.identity.AdminAudit;
import vn.edu.uit.nearby.nearby_backend.identity.AuditRecord;
import vn.edu.uit.nearby.nearby_backend.moderation.SellerRefundNotice;
import vn.edu.uit.nearby.nearby_backend.moderation.domain.dispute.Dispute;
import vn.edu.uit.nearby.nearby_backend.moderation.domain.dispute.SellerRefund;
import vn.edu.uit.nearby.nearby_backend.moderation.domain.dispute.SellerRefund.Method;
import vn.edu.uit.nearby.nearby_backend.moderation.domain.dispute.SellerRefund.Status;
import vn.edu.uit.nearby.nearby_backend.moderation.infrastructure.SellerRefundRepository;
import vn.edu.uit.nearby.nearby_backend.payment.DirectRefundPayments;
import vn.edu.uit.nearby.nearby_backend.payment.ReceivingAccountSaved;
import vn.edu.uit.nearby.nearby_backend.shared.constant.ErrorCodes;
import vn.edu.uit.nearby.nearby_backend.shared.error.ConflictException;
import vn.edu.uit.nearby.nearby_backend.shared.error.InvalidRequestException;
import vn.edu.uit.nearby.nearby_backend.shared.error.OperationNotAllowedException;
import vn.edu.uit.nearby.nearby_backend.shared.error.ResourceNotFoundException;
import vn.edu.uit.nearby.nearby_backend.transaction.TransactionSnapshot;

@Service
@Transactional
public class SellerRefundService implements AccountDeletionBlocker {

	private static final Duration ACCOUNT_POLL_INTERVAL = Duration.ofMinutes(5);

	private final SellerRefundRepository refunds;

	private final DirectRefundPayments payments;

	private final EvidenceImageService images;

	private final ModerationParameters parameters;

	private final AdminAudit audit;

	private final ApplicationEventPublisher events;

	private final Clock clock;

	SellerRefundService(SellerRefundRepository refunds, DirectRefundPayments payments, EvidenceImageService images,
			ModerationParameters parameters, AdminAudit audit, ApplicationEventPublisher events, Clock clock) {
		this.refunds = refunds;
		this.payments = payments;
		this.images = images;
		this.parameters = parameters;
		this.audit = audit;
		this.events = events;
		this.clock = clock;
	}

	void create(Dispute dispute, TransactionSnapshot trade, @Nullable UUID paymentId, long amount, Instant now) {
		Instant accountDeadline = now.plus(parameters.sellerRefundAccountWait());
		SellerRefund refund = new SellerRefund(dispute.getId(), trade.id(), trade.buyerId(), trade.sellerId(),
				paymentId, amount, Objects.requireNonNull(dispute.getResolutionNote()), accountDeadline,
				first(now.plus(ACCOUNT_POLL_INTERVAL), accountDeadline));
		if (payments.hasReceivingAccount(trade.buyerId())) {
			request(refund, now, false);
		}
		refunds.saveAndFlush(refund);
		notifyBuyer(refund, refund.getStatus() == Status.WAITING_ACCOUNT
				? "hãy thêm tài khoản để nhận tiền hoàn, hoặc nhận tiền mặt" : "Nearby đã yêu cầu người bán hoàn tiền",
				now);
		notifySeller(refund, refund.getStatus() == Status.WAITING_ACCOUNT
				? "có yêu cầu hoàn tiền, người mua chưa thêm tài khoản" : "bạn có yêu cầu hoàn tiền mới", now);
	}

	boolean existsForTrade(UUID tradeId) {
		return refunds.existsByTransactionId(tradeId);
	}

	@Transactional(readOnly = true)
	Optional<RefundView> view(UUID disputeId, @Nullable UUID caller, boolean withProof) {
		return refunds.findById(disputeId).map(refund -> viewOf(refund, caller, withProof));
	}

	@Transactional(readOnly = true)
	public RefundView forTrade(UUID userId, UUID tradeId) {
		return refunds.findByTransactionId(tradeId)
			.filter(refund -> refund.isParty(userId))
			.map(refund -> viewOf(refund, userId, false))
			.orElseThrow(SellerRefundService::notFound);
	}

	@Transactional(readOnly = true)
	public RefundQr qr(UUID userId, UUID disputeId) {
		SellerRefund refund = party(refunds.findById(disputeId), userId);
		requireRole(refund, userId, Role.SELLER);
		requireStatus(refund, Status.REQUESTED, Status.ESCALATED);
		String memo = "HT-" + disputeId.toString().replace("-", "").substring(0, 16);
		String payload = payments.transferPayload(refund.getBuyerId(), refund.getAmount(), memo)
			.orElseThrow(() -> new ConflictException(ErrorCodes.SELLER_REFUND_ACCOUNT_REQUIRED,
					"The buyer has not added a receiving account."));
		return new RefundQr(payload, memo, refund.getAmount());
	}

	public RefundView sent(UUID userId, UUID disputeId, Method method, List<UUID> imageIds) {
		SellerRefund refund = party(refunds.findLockedById(disputeId), userId);
		requireRole(refund, userId, Role.SELLER);
		requireStatus(refund, Status.WAITING_ACCOUNT, Status.REQUESTED, Status.ESCALATED);
		if (method == Method.BANK_TRANSFER_QR && (refund.getStatus() == Status.WAITING_ACCOUNT
				|| !payments.hasReceivingAccount(refund.getBuyerId()))) {
			throw new ConflictException(ErrorCodes.SELLER_REFUND_ACCOUNT_REQUIRED,
					"The buyer has not added a receiving account.");
		}
		if (imageIds.isEmpty()) {
			throw InvalidRequestException.invalidField("imageIds", "at least one proof image");
		}
		List<String> keys = images.usableKeys(userId, imageIds, 3, "imageIds");
		if (images.markAttached(imageIds, "DISPUTE", disputeId) != imageIds.size()) {
			throw new ConflictException(ErrorCodes.IMAGE_INVALID, "One of the photos was already attached.");
		}
		Instant now = clock.instant();
		Instant deadline = now.plus(parameters.sellerRefundConfirmTime());
		refund.sent(method, keys, now, deadline, first(now.plus(parameters.sellerRefundReminder()), deadline));
		notifyBuyer(refund, "người bán đã báo hoàn tiền, hãy xem chứng từ và phản hồi", now);
		return viewOf(refunds.saveAndFlush(refund), userId, true);
	}

	public RefundView confirm(UUID userId, UUID disputeId) {
		SellerRefund refund = party(refunds.findLockedById(disputeId), userId);
		requireRole(refund, userId, Role.BUYER);
		if (refund.getStatus() != Status.COMPLETED) {
			requireStatus(refund, Status.SENT);
			complete(refund, clock.instant(), "đã được người mua xác nhận");
		}
		return viewOf(refunds.saveAndFlush(refund), userId, true);
	}

	public RefundView notReceived(UUID userId, UUID disputeId, String note) {
		SellerRefund refund = party(refunds.findLockedById(disputeId), userId);
		requireRole(refund, userId, Role.BUYER);
		requireStatus(refund, Status.SENT);
		escalate(refund, requiredReason(note), clock.instant());
		return viewOf(refunds.saveAndFlush(refund), userId, true);
	}

	public RefundView review(UUID staffId, UUID disputeId, Review action, long version, String reason) {
		SellerRefund refund = refunds.findLockedById(disputeId).orElseThrow(SellerRefundService::notFound);
		if (refund.isParty(staffId)) {
			throw new OperationNotAllowedException(ErrorCodes.SAME_OPERATOR_FORBIDDEN,
					"A party cannot review their own seller refund.");
		}
		if (!Objects.equals(refund.getVersion(), version)) {
			throw new ConflictException(ErrorCodes.VERSION_CONFLICT, "The seller refund changed. Refresh it first.");
		}
		requireStatus(refund, Status.ESCALATED);
		String explanation = requiredReason(reason);
		Instant now = clock.instant();
		switch (action) {
			case EXTEND -> {
				if (refund.isExtended()) {
					throw conflict("The seller refund has already been extended.");
				}
				request(refund, now, true);
				noticeToBoth(refund, "Nearby đã gia hạn yêu cầu hoàn tiền", now);
			}
			case COMPLETE -> complete(refund, now, "đã được Nearby xác nhận");
			case CLOSE -> close(refund, now, "Nearby đã đóng yêu cầu vì không thu được tiền");
		}
		audit.record(AuditRecord.of(staffId, "SELLER_REFUND_" + action.name(), "DISPUTE", disputeId)
			.withBefore(Map.of("status", Status.ESCALATED.name()))
			.withAfter(Map.of("status", refund.getStatus().name()))
			.withReason(explanation));
		return viewOf(refunds.saveAndFlush(refund), null, true);
	}

	@ApplicationModuleListener
	void accountSaved(ReceivingAccountSaved event) {
		for (UUID id : refunds.findByBuyerIdAndStatusOrderByDisputeId(event.userId(), Status.WAITING_ACCOUNT)) {
			SellerRefund refund = refunds.findLockedById(id).orElseThrow();
			if (refund.getStatus() == Status.WAITING_ACCOUNT
					&& !event.occurredAt().isAfter(Objects.requireNonNull(refund.getDeadlineAt()))) {
				accountReady(refund, event.occurredAt());
			}
		}
	}

	public void processDue(UUID disputeId, Instant now) {
		refunds.findLockedById(disputeId)
			.filter(refund -> refund.getNextActionAt() != null && !now.isBefore(refund.getNextActionAt()))
			.ifPresent(refund -> process(refund, now));
	}

	@Override
	@Transactional(readOnly = true)
	public List<String> pendingObligations(UUID userId) {
		return refunds.existsBySellerIdAndStatusNotIn(userId, List.of(Status.COMPLETED, Status.CLOSED))
				? List.of("SELLER_REFUND_PENDING") : List.of();
	}

	private void process(SellerRefund refund, Instant now) {
		Instant deadline = Objects.requireNonNull(refund.getDeadlineAt());
		boolean overdue = !now.isBefore(deadline);
		switch (refund.getStatus()) {
			case WAITING_ACCOUNT -> {
				if (overdue) {
					close(refund, now, "đã hết hạn thêm tài khoản nhận tiền hoàn");
				}
				else if (payments.hasReceivingAccount(refund.getBuyerId())) {
					accountReady(refund, now);
				}
				else {
					refund.schedule(first(now.plus(ACCOUNT_POLL_INTERVAL), deadline));
				}
			}
			case REQUESTED -> {
				if (overdue) {
					escalate(refund, null, now);
				}
				else {
					notifySeller(refund, "sắp tới hạn hoàn tiền cho người mua", now);
					refund.schedule(deadline);
				}
			}
			case SENT -> {
				if (overdue) {
					complete(refund, now, "đã tự xác nhận sau thời hạn phản hồi");
				}
				else {
					notifyBuyer(refund, "hãy xác nhận hoặc báo chưa nhận tiền hoàn", now);
					refund.schedule(deadline);
				}
			}
			default -> {
			}
		}
	}

	private void request(SellerRefund refund, Instant now, boolean extension) {
		Instant deadline = now.plus(parameters.sellerRefundPayTime());
		Instant reminder = deadline.minus(parameters.sellerRefundReminder());
		refund.request(deadline, reminder.isBefore(now) ? now : reminder, extension);
	}

	private void accountReady(SellerRefund refund, Instant at) {
		request(refund, at, false);
		noticeToBoth(refund, "người mua đã thêm tài khoản, thời hạn hoàn tiền đã bắt đầu", at);
	}

	private void close(SellerRefund refund, Instant now, String message) {
		refund.finish(Status.CLOSED, now);
		noticeToBoth(refund, message, now);
	}

	private void complete(SellerRefund refund, Instant now, String message) {
		if (refund.getPaymentId() != null) {
			payments.markSellerRefunded(refund.getPaymentId(), now);
		}
		refund.finish(Status.COMPLETED, now);
		noticeToBoth(refund, "yêu cầu hoàn tiền " + message, now);
	}

	private void escalate(SellerRefund refund, @Nullable String note, Instant now) {
		refund.escalate(note);
		noticeToBoth(refund, "yêu cầu hoàn tiền đã chuyển cho Nearby xử lý", now);
	}

	private void noticeToBoth(SellerRefund refund, String message, Instant now) {
		notifyBuyer(refund, message, now);
		notifySeller(refund, message, now);
	}

	private void notifyBuyer(SellerRefund refund, String message, Instant now) {
		events.publishEvent(new SellerRefundNotice(refund.getDisputeId(), refund.getTransactionId(),
				refund.getBuyerId(), message, now));
	}

	private void notifySeller(SellerRefund refund, String message, Instant now) {
		events.publishEvent(new SellerRefundNotice(refund.getDisputeId(), refund.getTransactionId(),
				refund.getSellerId(), message, now));
	}

	private RefundView viewOf(SellerRefund refund, @Nullable UUID caller, boolean withProof) {
		Role role = caller == null ? null : refund.getBuyerId().equals(caller) ? Role.BUYER : Role.SELLER;
		List<String> proof = withProof ? java.util.Arrays.stream(refund.getEvidenceKeys()).map(images::linkOf).toList()
				: List.of();
		return new RefundView(refund.getDisputeId(), refund.getStatus(), refund.getAmount(), role, refund.getMethod(),
				refund.getNote(), refund.getDeadlineAt(), refund.getSentAt(), refund.getCompletedAt(),
				refund.getNotReceivedNote(), refund.isExtended(), refund.getVersion(), proof);
	}

	private static SellerRefund party(Optional<SellerRefund> refund, UUID userId) {
		return refund.filter(found -> found.isParty(userId)).orElseThrow(SellerRefundService::notFound);
	}

	private static void requireRole(SellerRefund refund, UUID actor, Role expected) {
		UUID expectedActor = expected == Role.BUYER ? refund.getBuyerId() : refund.getSellerId();
		if (!expectedActor.equals(actor)) {
			throw new OperationNotAllowedException(ErrorCodes.ACCESS_DENIED, "The other party must do this.");
		}
	}

	private static void requireStatus(SellerRefund refund, Status... permitted) {
		if (!List.of(permitted).contains(refund.getStatus())) {
			throw conflict("This action does not fit the current seller refund status.");
		}
	}

	private static String requiredReason(String note) {
		if (note.isBlank()) {
			throw InvalidRequestException.invalidField("note", "a reason is required");
		}
		return note.strip();
	}

	private static Instant first(Instant first, Instant second) {
		return first.isBefore(second) ? first : second;
	}

	private static ConflictException conflict(String detail) {
		return new ConflictException(ErrorCodes.SELLER_REFUND_STATUS_CONFLICT, detail);
	}

	private static ResourceNotFoundException notFound() {
		return new ResourceNotFoundException(ErrorCodes.SELLER_REFUND_NOT_FOUND, "Seller refund not found.");
	}

	public enum Role {

		BUYER, SELLER

	}

	public enum Review {

		EXTEND, COMPLETE, CLOSE

	}

	public record RefundQr(String qrPayload, String transferMemo, long amount) {
	}

	public record RefundView(UUID disputeId, Status status, long amount, @Nullable Role role, @Nullable Method method,
			String note, @Nullable Instant deadlineAt, @Nullable Instant sentAt, @Nullable Instant completedAt,
			@Nullable String notReceivedNote, boolean extended, long version, List<String> proofUrls) {
	}

}
