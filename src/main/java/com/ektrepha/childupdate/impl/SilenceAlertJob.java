package com.ektrepha.childupdate.impl;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ektrepha.caremanager.OutboxEventWriter;
import com.ektrepha.caremanager.event.ActivityAlertRaisedPayload;
import com.ektrepha.model.ActivityAlert;
import com.ektrepha.model.ActivityAlertStatus;
import com.ektrepha.model.ActivityAlertType;
import com.ektrepha.model.Booking;
import com.ektrepha.model.BookingAttendance;
import com.ektrepha.model.BookingDutyUpdate;
import com.ektrepha.notification.service.PushSenderService;
import com.ektrepha.repository.ActivityAlertRepository;
import com.ektrepha.repository.BookingAttendanceRepository;
import com.ektrepha.repository.BookingDutyUpdateRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Nudges the nanny when a booking that's checked in and IN_PROGRESS today has gone quiet for over
 * an hour with no duty update logged at all. Same per-row try/catch, non-{@code @Transactional}
 * sweep shape as {@code AttendanceAlertJob} - one row's failure must never block the next.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SilenceAlertJob {

	private static final Duration SILENCE_THRESHOLD = Duration.ofMinutes(60);
	private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");

	private final BookingAttendanceRepository bookingAttendanceRepository;
	private final BookingDutyUpdateRepository bookingDutyUpdateRepository;
	private final ActivityAlertRepository activityAlertRepository;
	private final PushSenderService pushSenderService;
	private final OutboxEventWriter outboxEventWriter;

	@Scheduled(cron = "${app.live-parent-updates.silence-alert-cron:0 */5 * * * *}")
	public void sweep() {
		Instant cutoff = Instant.now().minus(SILENCE_THRESHOLD);
		for (BookingAttendance row : bookingAttendanceRepository.findCheckedInTodayInProgress(LocalDate.now(INDIA_ZONE))) {
			try {
				Booking booking = row.getBooking();
				Optional<BookingDutyUpdate> last = bookingDutyUpdateRepository.findTopByBooking_IdOrderByCreatedAtDesc(booking.getId());
				boolean silent = last.isEmpty() || last.get().getCreatedAt().isBefore(cutoff);
				if (!silent) {
					continue;
				}
				if (activityAlertRepository.findByBooking_IdAndTypeAndStatus(booking.getId(), ActivityAlertType.SILENCE, ActivityAlertStatus.OPEN).isPresent()) {
					continue;
				}
				ActivityAlert alert = activityAlertRepository.save(ActivityAlert.builder()
						.booking(booking).type(ActivityAlertType.SILENCE)
						.note("No duty update logged in over an hour")
						.build());
				pushSenderService.sendToUser(booking.getNanny().getUser().getId(),
						"Log an update", "It's been a while since your last update - let the family know how things are going.");
				outboxEventWriter.write("ActivityAlertRaised",
						new ActivityAlertRaisedPayload(alert.getId(), booking.getId(), alert.getType().name(), alert.getNote()));
				log.warn("Silence alert raised: bookingId={}", booking.getId());
			} catch (RuntimeException e) {
				log.error("Could not process silence alert for bookingAttendanceId={}", row.getId(), e);
			}
		}
	}

}
