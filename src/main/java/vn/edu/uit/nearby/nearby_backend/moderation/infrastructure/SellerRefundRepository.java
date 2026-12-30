package vn.edu.uit.nearby.nearby_backend.moderation.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import vn.edu.uit.nearby.nearby_backend.moderation.domain.dispute.SellerRefund;
import vn.edu.uit.nearby.nearby_backend.moderation.domain.dispute.SellerRefund.Status;

public interface SellerRefundRepository extends JpaRepository<SellerRefund, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT r FROM SellerRefund r WHERE r.disputeId = :id")
	Optional<SellerRefund> findLockedById(UUID id);

	Optional<SellerRefund> findByTransactionId(UUID transactionId);

	boolean existsByTransactionId(UUID transactionId);

	boolean existsBySellerIdAndStatusNotIn(UUID sellerId, List<Status> statuses);

	@Query("SELECT r.disputeId FROM SellerRefund r WHERE r.buyerId = :buyerId AND r.status = :status ORDER BY r.disputeId")
	List<UUID> findByBuyerIdAndStatusOrderByDisputeId(UUID buyerId, Status status);

	@Query("""
			SELECT r.disputeId FROM SellerRefund r WHERE r.nextActionAt <= :now
			ORDER BY r.nextActionAt, r.disputeId
			""")
	List<UUID> due(Instant now, Pageable page);

}
