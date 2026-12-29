package vn.edu.uit.nearby.nearby_backend.moderation.domain.dispute;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Getter
@Entity
@Table(name = "seller_refunds")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SellerRefund {

	@Id
	private UUID disputeId;

	private UUID transactionId;

	private UUID buyerId;

	private UUID sellerId;

	private @Nullable UUID paymentId;

	private long amount;

	@Enumerated(EnumType.STRING)
	private Status status;

	@Enumerated(EnumType.STRING)
	private @Nullable Method method;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(columnDefinition = "varchar(200)[]")
	private String[] evidenceKeys = {};

	private String note;

	private @Nullable String notReceivedNote;

	private @Nullable Instant deadlineAt;

	private @Nullable Instant nextActionAt;

	private @Nullable Instant sentAt;

	private @Nullable Instant completedAt;

	private boolean extended;

	@Version
	private Long version;

	public SellerRefund(UUID disputeId, UUID transactionId, UUID buyerId, UUID sellerId, @Nullable UUID paymentId,
			long amount, String note, Instant accountDeadline, Instant checkAccountAt) {
		this.disputeId = disputeId;
		this.transactionId = transactionId;
		this.buyerId = buyerId;
		this.sellerId = sellerId;
		this.paymentId = paymentId;
		this.amount = amount;
		this.note = note;
		this.status = Status.WAITING_ACCOUNT;
		this.deadlineAt = accountDeadline;
		this.nextActionAt = checkAccountAt;
	}

	public void request(Instant deadline, Instant remindAt, boolean extension) {
		this.status = Status.REQUESTED;
		this.deadlineAt = deadline;
		this.nextActionAt = remindAt;
		this.extended = this.extended || extension;
	}

	public void sent(Method paymentMethod, List<String> photos, Instant now, Instant deadline, Instant remindAt) {
		this.status = Status.SENT;
		this.method = paymentMethod;
		this.evidenceKeys = photos.toArray(String[]::new);
		this.notReceivedNote = null;
		this.sentAt = now;
		this.deadlineAt = deadline;
		this.nextActionAt = remindAt;
	}

	public void escalate(@Nullable String reason) {
		this.status = Status.ESCALATED;
		this.notReceivedNote = reason;
		this.nextActionAt = null;
	}

	public void finish(Status finalStatus, Instant now) {
		this.status = finalStatus;
		this.completedAt = finalStatus == Status.COMPLETED ? now : null;
		this.nextActionAt = null;
	}

	public void schedule(Instant nextAction) {
		this.nextActionAt = nextAction;
	}

	public boolean isParty(UUID userId) {
		return buyerId.equals(userId) || sellerId.equals(userId);
	}

	public enum Status {

		WAITING_ACCOUNT, REQUESTED, SENT, ESCALATED, COMPLETED, CLOSED

	}

	public enum Method {

		CASH, BANK_TRANSFER_QR

	}

}
