package vn.edu.uit.nearby.nearby_backend.payment;

import java.time.Instant;
import java.util.UUID;

/** A receiving account can now be used. Carries no bank details. */
public record ReceivingAccountSaved(UUID userId, Instant occurredAt) {
}
