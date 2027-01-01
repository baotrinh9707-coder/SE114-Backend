package vn.edu.uit.nearby.nearby_backend.transaction.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static vn.edu.uit.nearby.nearby_backend.transaction.domain.TransactionFixtures.NOW;
import static vn.edu.uit.nearby.nearby_backend.transaction.domain.TransactionFixtures.TIMINGS;
import static vn.edu.uit.nearby.nearby_backend.transaction.domain.TransactionTests.assertCode;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import vn.edu.uit.nearby.nearby_backend.shared.error.ConflictException;
import vn.edu.uit.nearby.nearby_backend.shared.error.OperationNotAllowedException;

@DisplayName("Transaction.choosePaymentMethod (FR-PM-01, for Payment)")
class TransactionPaymentMethodTests {

	@Test
	@DisplayName("the buyer of an ACCEPTED transaction chooses; a SET_PAYMENT_METHOD row is recorded")
	void buyerChooses() {
		Transaction transaction = TransactionFixtures.accepted();

		HistoryEntry entry = transaction.choosePaymentMethod(transaction.getBuyerId(), PaymentMethod.SAFE_PAYMENT, NOW);

		assertThat(transaction.getPaymentMethod()).isEqualTo(PaymentMethod.SAFE_PAYMENT);
		assertThat(entry.action()).isEqualTo(TransactionAction.SET_PAYMENT_METHOD);
		assertThat(entry.reason()).isEqualTo("SAFE_PAYMENT");
	}

	@Test
	@DisplayName("the seller may not choose (403); an OFFERED transaction cannot be paid (409)")
	void guards() {
		Transaction accepted = TransactionFixtures.accepted();
		Transaction offered = TransactionFixtures.offered();

		assertThatThrownBy(() -> accepted.choosePaymentMethod(accepted.getSellerId(), PaymentMethod.CASH, NOW))
			.isInstanceOf(OperationNotAllowedException.class);
		assertThatThrownBy(() -> offered.choosePaymentMethod(offered.getBuyerId(), PaymentMethod.CASH, NOW))
			.isInstanceOf(ConflictException.class);
	}

	@Test
	@DisplayName("once a party confirmed, Safe Payment can no longer be chosen; paying directly still can")
	void safePaymentNeedsToComeBeforeTheHandover() {
		Transaction transaction = TransactionFixtures.accepted();
		transaction.confirmHandover(transaction.getSellerId(), NOW, TIMINGS);

		assertCode(() -> transaction.choosePaymentMethod(transaction.getBuyerId(), PaymentMethod.SAFE_PAYMENT, NOW),
				ConflictException.class, "CONFIRMATION_RECORDED");
		assertThat(transaction.getPaymentMethod()).isEqualTo(PaymentMethod.CASH);

		transaction.choosePaymentMethod(transaction.getBuyerId(), PaymentMethod.BANK_TRANSFER_QR, NOW);

		assertThat(transaction.getPaymentMethod()).isEqualTo(PaymentMethod.BANK_TRANSFER_QR);
	}

	@ParameterizedTest
	@ValueSource(strings = { "NONE", "PENDING", "FAILED", "EXPIRED", "REFUND_PENDING" })
	@DisplayName("Safe Payment without held money: neither party confirms, the sale is not marked "
			+ "(409 SAFE_PAYMENT_NOT_HELD)")
	void unpaidSafePaymentBlocksCompletion(String paymentStatus) {
		Transaction transaction = safePayment(paymentStatus);

		assertCode(() -> transaction.confirmHandover(transaction.getSellerId(), NOW, TIMINGS), ConflictException.class,
				"SAFE_PAYMENT_NOT_HELD");
		assertCode(() -> transaction.confirmReceipt(transaction.getBuyerId(), NOW, TIMINGS), ConflictException.class,
				"SAFE_PAYMENT_NOT_HELD");
		assertCode(() -> transaction.markSoldToBuyer(transaction.getSellerId(), NOW, TIMINGS), ConflictException.class,
				"SAFE_PAYMENT_NOT_HELD");

		assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.ACCEPTED);
		assertThat(transaction.hasConfirmation()).isFalse();
		assertThat(transaction.getSaleMarkedAt()).isNull();
	}

	@Test
	@DisplayName("Safe Payment with the money held completes after both confirmations")
	void heldSafePaymentCompletes() {
		Transaction transaction = safePayment(Transaction.MONEY_HELD);

		transaction.confirmHandover(transaction.getSellerId(), NOW, TIMINGS);
		transaction.confirmReceipt(transaction.getBuyerId(), NOW, TIMINGS);

		assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
	}

	@Test
	@DisplayName("switching an unpaid Safe Payment back to CASH lets the parties confirm again")
	void backToCash() {
		Transaction transaction = safePayment("EXPIRED");
		transaction.choosePaymentMethod(transaction.getBuyerId(), PaymentMethod.CASH, NOW);

		transaction.confirmHandover(transaction.getSellerId(), NOW, TIMINGS);

		assertThat(transaction.getSellerConfirmedAt()).isEqualTo(NOW);
	}

	private static Transaction safePayment(String paymentStatus) {
		Transaction transaction = TransactionFixtures.accepted();
		transaction.choosePaymentMethod(transaction.getBuyerId(), PaymentMethod.SAFE_PAYMENT, NOW);
		transaction.recordPaymentStatus(paymentStatus, NOW);
		return transaction;
	}

}
