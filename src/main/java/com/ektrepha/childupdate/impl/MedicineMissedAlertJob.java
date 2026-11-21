package com.ektrepha.childupdate.impl;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ektrepha.caremanager.OutboxEventWriter;
import com.ektrepha.caremanager.event.ActivityAlertRaisedPayload;
import com.ektrepha.model.ActivityAlert;
import com.ektrepha.model.ActivityAlertStatus;
import com.ektrepha.model.ActivityAlertType;
import com.ektrepha.model.Booking;
import com.ektrepha.model.DutyUpdateType;
import com.ektrepha.model.MedicineSchedule;
import com.ektrepha.notification.service.PushSenderService;
import com.ektrepha.repository.ActivityAlertRepository;
import com.ektrepha.repository.BookingDutyUpdateRepository;
import com.ektrepha.repository.MedicineScheduleRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Flags a dose that's more than 30 minutes past its scheduled time with no matching MEDICINE
 * update logged within a +/-60min window. Same per-row try/catch, non-{@code @Transactional}
 * sweep shape as {@code AttendanceAlertJob}.
 * <p>
 * NOTE: two different missed doses on the same day for the same booking currently collapse into
 * one open MEDICINE_MISSED alert until it's acked/resolved (the DB's partial unique index is per
 * booking+type, not per schedule/dose) - finer per-dose dedup is deliberately deferred.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MedicineMissedAlertJob {

	private static final Duration MISSED_GRACE = Duration.ofMinutes(30);
	private static final Duration MATCH_WINDOW = Duration.ofMinutes(60);
	private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");

	private final MedicineScheduleRepository medicineScheduleRepository;
	private final BookingDutyUpdateRepository bookingDutyUpdateRepository;
	private final ActivityAlertRepository activityAlertRepository;
	private final PushSenderService pushSenderService;
	private final OutboxEventWriter outboxEventWriter;

	@Scheduled(cron = "${app.live-parent-updates.medicine-missed-alert-cron:0 */5 * * * *}")
	public void sweep() {
		LocalDate today = LocalDate.now(INDIA_ZONE);
		Instant now = Instant.now();
		for (MedicineSchedule schedule : medicineScheduleRepository.findByActiveTrue()) {
			try {
				Instant scheduledInstant = today.atTime(schedule.getScheduledTime()).atZone(INDIA_ZONE).toInstant();
				if (scheduledInstant.isAfter(now.minus(MISSED_GRACE))) {
					continue; // not yet due to be flagged
				}
				Booking booking = schedule.getBooking();
				boolean given = bookingDutyUpdateRepository.existsByBooking_IdAndTypeAndCreatedAtBetween(
						booking.getId(), DutyUpdateType.MEDICINE, scheduledInstant.minus(MATCH_WINDOW), scheduledInstant.plus(MATCH_WINDOW));
				if (given) {
					continue;
				}
				if (activityAlertRepository.findByBooking_IdAndTypeAndStatus(booking.getId(), ActivityAlertType.MEDICINE_MISSED, ActivityAlertStatus.OPEN).isPresent()) {
					continue;
				}
				ActivityAlert alert = activityAlertRepository.save(ActivityAlert.builder()
						.booking(booking).type(ActivityAlertType.MEDICINE_MISSED)
						.note(schedule.getName() + " dose scheduled for " + schedule.getScheduledTime() + " may have been missed")
						.build());
				pushSenderService.sendToUser(booking.getNanny().getUser().getId(),
						"Medicine check", "Has " + schedule.getName() + " been given today?");
				pushSenderService.sendToUser(booking.getParent().getUser().getId(),
						"Medicine check", "We're checking in with your nanny about today's " + schedule.getName() + " schedule.");
				outboxEventWriter.write("ActivityAlertRaised",
						new ActivityAlertRaisedPayload(alert.getId(), booking.getId(), alert.getType().name(), alert.getNote()));
				log.warn("Medicine missed alert raised: bookingId={}, medicineScheduleId={}", booking.getId(), schedule.getId());
			} catch (RuntimeException e) {
				log.error("Could not process medicine-missed alert for medicineScheduleId={}", schedule.getId(), e);
			}
		}
	}

}
