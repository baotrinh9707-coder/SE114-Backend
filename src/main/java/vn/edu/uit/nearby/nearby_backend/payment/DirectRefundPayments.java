package vn.edu.uit.nearby.nearby_backend.payment;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Payment data needed when a seller repays a buyer directly following a dispute. */
public interface DirectRefundPayments {

	boolean hasReceivingAccount(UUID buyerId);

	Optional<String> transferPayload(UUID buyerId, long amount, String memo);

	void markSellerRefunded(UUID paymentId, Instant completedAt);

}
