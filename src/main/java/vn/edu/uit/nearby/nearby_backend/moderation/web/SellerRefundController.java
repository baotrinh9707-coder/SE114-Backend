package vn.edu.uit.nearby.nearby_backend.moderation.web;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import vn.edu.uit.nearby.nearby_backend.moderation.application.SellerRefundService;
import vn.edu.uit.nearby.nearby_backend.moderation.application.SellerRefundService.RefundQr;
import vn.edu.uit.nearby.nearby_backend.moderation.application.SellerRefundService.RefundView;
import vn.edu.uit.nearby.nearby_backend.moderation.application.SellerRefundService.Review;
import vn.edu.uit.nearby.nearby_backend.moderation.domain.dispute.SellerRefund.Method;
import vn.edu.uit.nearby.nearby_backend.shared.constant.ApiPaths;
import vn.edu.uit.nearby.nearby_backend.shared.security.AdminPermissions;
import vn.edu.uit.nearby.nearby_backend.shared.security.CurrentUser;

@RestController
public class SellerRefundController {

	private static final String REFUND = ApiPaths.DISPUTE_DETAIL + "/seller-refund";

	private final SellerRefundService service;

	public SellerRefundController(SellerRefundService service) {
		this.service = service;
	}

	@Operation(operationId = "getSellerRefundByTrade")
	@GetMapping(ApiPaths.DISPUTES_BASE + "/seller-refund")
	public RefundView byTrade(@RequestParam UUID transactionId) {
		return service.forTrade(CurrentUser.requireId(), transactionId);
	}

	@Operation(operationId = "getSellerRefundQr")
	@GetMapping(REFUND + "/qr")
	public ResponseEntity<RefundQr> qr(@PathVariable UUID disputeId) {
		return ResponseEntity.ok()
			.cacheControl(CacheControl.noStore())
			.body(service.qr(CurrentUser.requireId(), disputeId));
	}

	@Operation(operationId = "markSellerRefundSent")
	@PostMapping(REFUND + "/sent")
	public RefundView sent(@PathVariable UUID disputeId, @Valid @RequestBody Sent body) {
		return service.sent(CurrentUser.requireId(), disputeId, body.method(), body.imageIds());
	}

	@Operation(operationId = "confirmSellerRefund")
	@PostMapping(REFUND + "/confirm")
	public RefundView confirm(@PathVariable UUID disputeId) {
		return service.confirm(CurrentUser.requireId(), disputeId);
	}

	@Operation(operationId = "contestSellerRefund")
	@PostMapping(REFUND + "/not-received")
	public RefundView notReceived(@PathVariable UUID disputeId, @Valid @RequestBody Note body) {
		return service.notReceived(CurrentUser.requireId(), disputeId, body.note());
	}

	@Operation(operationId = "reviewSellerRefund")
	@PreAuthorize(AdminPermissions.DISPUTES_DECIDE)
	@PostMapping(ApiPaths.ADMIN_DISPUTES + "/{disputeId}/seller-refund/{action:extend|complete|close}")
	public RefundView review(@PathVariable UUID disputeId, @PathVariable String action,
			@Valid @RequestBody StaffReview body) {
		return service.review(CurrentUser.requireId(), disputeId, Review.valueOf(action.toUpperCase(Locale.ROOT)),
				body.version(), body.note());
	}

	record Sent(@NotNull Method method, @NotNull @Size(min = 1, max = 3) List<@NotNull UUID> imageIds) {
	}

	record Note(@NotBlank @Size(max = 500) String note) {
	}

	record StaffReview(@NotNull Long version, @NotBlank @Size(max = 500) String note) {
	}

}
