package vn.edu.uit.nearby.nearby_backend.payment.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.nearby.nearby_backend.payment.DirectRefundPayments;
import vn.edu.uit.nearby.nearby_backend.payment.domain.VietQrPayload;
import vn.edu.uit.nearby.nearby_backend.payment.infrastructure.PaymentRepository;
import vn.edu.uit.nearby.nearby_backend.payment.infrastructure.PayoutAccountRepository;

@Service
class DirectRefundPaymentService implements DirectRefundPayments {

	private final PaymentRepository payments;

	private final PayoutAccountRepository accounts;

	private final PayoutAccountKey key;

	DirectRefundPaymentService(PaymentRepository payments, PayoutAccountRepository accounts, PayoutAccountKey key) {
		this.payments = payments;
		this.accounts = accounts;
		this.key = key;
	}

	@Override
	@Transactional(readOnly = true)
	public boolean hasReceivingAccount(UUID buyerId) {
		return accounts.findActiveByUserId(buyerId).isPresent();
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<String> transferPayload(UUID buyerId, long amount, String memo) {
		return accounts.findActiveByUserId(buyerId)
			.map(account -> VietQrPayload.of(account.getBankBin(), account.number(key.requireCipher()).digits(), amount,
					memo));
	}

	@Override
	@Transactional
	public void markSellerRefunded(UUID paymentId, Instant completedAt) {
		payments.findLockedById(paymentId).orElseThrow().markSellerRefunded(completedAt);
	}

}
