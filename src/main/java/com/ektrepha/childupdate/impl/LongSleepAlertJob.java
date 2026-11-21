package com.ektrepha.childupdate.impl;

import java.time.Duration;
import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ektrepha.caremanager.OutboxEventWriter;
import com.ektrepha.caremanager.event.ActivityAlertRaisedPayload;
import com.ektrepha.model.ActivityAlert;
import com.ektrepha.model.ActivityAlertStatus;
import com.ektrepha.model.ActivityAlertType;
import com.ektrepha.model.Booking;
import com.ektrepha.model.BookingDutyUpdate;
import com.ektrepha.model.DutyUpdateType;
import com.ektrepha.notification.service.PushSenderService;
import com.ektrepha.repository.ActivityAlertRepository;
import com.ektrepha.repository.BookingDutyUpdateRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Flags a nap that's gone on more than 3 hours with no matching NAP_END logged yet. Same per-row
 * try/catch, non-{@code @Transactional} sweep shape as {@code AttendanceAlertJob} -
 * {@code BookingDutyUpdateRepository#findByTypeAndCreatedAtBefore} JOIN FETCHes booking/parent/user
 * up front since there is no surrounding transaction here to lazily resolve them later.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LongSleepAlertJob {

	private static final Duration LONG_SLEEP_THRESHOLD = Duration.ofHours(3);

	private final BookingDutyUpdateRepository bookingDutyUpdateRepository;
	private final ActivityAlertRepository activityAlertRepository;
	private final PushSenderService pushSenderService;
	private final OutboxEventWriter outboxEventWriter;

	@Scheduled(cron = "${app.live-parent-updates.long-sleep-alert-cron:0 */5 * * * *}")
	public void sweep() {
		Instant cutoff = Instant.now().minus(LONG_SLEEP_THRESHOLD);
		for (BookingDutyUpdate napStart : bookingDutyUpdateRepository.findByTypeAndCreatedAtBefore(DutyUpdateType.NAP_START, cutoff)) {
			try {
				Booking booking = napStart.getBooking();
				if (bookingDutyUpdateRepository.existsByBooking_IdAndTypeAndCreatedAtAfter(booking.getId(), DutyUpdateType.NAP_END, napStart.getCreatedAt())) {
					continue; // already woke up
				}
				if (activityAlertRepository.findByBooking_IdAndTypeAndStatus(booking.getId(), ActivityAlertType.LONG_SLEEP, ActivityAlertStatus.OPEN).isPresent()) {
					continue;
				}
				ActivityAlert alert = activityAlertRepository.save(ActivityAlert.builder()
						.booking(booking).type(ActivityAlertType.LONG_SLEEP)
						.note("Nap has lasted more than 3 hours with no NAP_END logged")
						.build());
				pushSenderService.sendToUser(booking.getParent().getUser().getId(),
						"Still napping", "Naptime has gone on for a while - checking in is always okay.");
				outboxEventWriter.write("ActivityAlertRaised",
						new ActivityAlertRaisedPayload(alert.getId(), booking.getId(), alert.getType().name(), alert.getNote()));
				log.warn("Long sleep alert raised: bookingId={}", booking.getId());
			} catch (RuntimeException e) {
				log.error("Could not process long-sleep alert for dutyUpdateId={}", napStart.getId(), e);
			}
		}
	}

}
