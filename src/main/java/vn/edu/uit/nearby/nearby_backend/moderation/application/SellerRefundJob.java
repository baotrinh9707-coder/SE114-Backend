package vn.edu.uit.nearby.nearby_backend.moderation.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import vn.edu.uit.nearby.nearby_backend.moderation.infrastructure.SellerRefundRepository;

@Component
class SellerRefundJob {

	private final SellerRefundRepository refunds;

	private final SellerRefundService service;

	private final Clock clock;

	SellerRefundJob(SellerRefundRepository refunds, SellerRefundService service, Clock clock) {
		this.refunds = refunds;
		this.service = service;
		this.clock = clock;
	}

	@Scheduled(cron = ModerationJobs.EVERY_5_MINUTES, zone = ModerationJobs.VIETNAM_ZONE)
	@SchedulerLock(name = "moderation.SellerRefundJob.process")
	public void run() {
		Instant now = clock.instant();
		for (UUID id : refunds.due(now, PageRequest.ofSize(ModerationJobs.BATCH_SIZE))) {
			service.processDue(id, now);
		}
	}

}
