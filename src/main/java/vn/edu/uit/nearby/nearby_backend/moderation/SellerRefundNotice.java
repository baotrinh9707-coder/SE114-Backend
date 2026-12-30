package vn.edu.uit.nearby.nearby_backend.moderation;

import java.time.Instant;
import java.util.UUID;

public record SellerRefundNotice(UUID disputeId, UUID transactionId, UUID recipient, String message,
		Instant occurredAt) {
}
