package com.ektrepha.childupdate.impl;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ektrepha.caremanager.OutboxEventWriter;
import com.ektrepha.caremanager.event.ActivityAlertRaisedPayload;
import com.ektrepha.childupdate.dto.request.DailyReportRatingRequest;
import com.ektrepha.childupdate.dto.response.DailyReportResponse;
import com.ektrepha.childupdate.dto.response.MedicineStatusResponse;
import com.ektrepha.childupdate.dto.response.TimelineItemResponse;
import com.ektrepha.childupdate.dto.response.WorriedResponse;
import com.ektrepha.childupdate.service.ParentActivityService;
import com.ektrepha.exception.BookingNotFoundException;
import com.ektrepha.exception.MediaNotFoundException;
import com.ektrepha.exception.UserNotFoundException;
import com.ektrepha.model.ActivityAlert;
import com.ektrepha.model.ActivityAlertStatus;
import com.ektrepha.model.ActivityAlertType;
import com.ektrepha.model.Booking;
import com.ektrepha.model.BookingDutyUpdate;
import com.ektrepha.model.DailyReportRating;
import com.ektrepha.model.DutyUpdateType;
import com.ektrepha.model.Media;
import com.ektrepha.model.MedicineSchedule;
import com.ektrepha.model.Parent;
import com.ektrepha.notification.service.PushSenderService;
import com.ektrepha.repository.ActivityAlertRepository;
import com.ektrepha.repository.BookingDutyUpdateRepository;
import com.ektrepha.repository.BookingRepository;
import com.ektrepha.repository.DailyReportRatingRepository;
import com.ektrepha.repository.MediaRepository;
import com.ektrepha.repository.MedicineScheduleRepository;
import com.ektrepha.repository.ParentRepository;
import com.ektrepha.storage.GcsPhotoUrlService;

import lombok.RequiredArgsConstructor;

/** See {@link ParentActivityService} - every method here is scoped to the calling parent's own booking (404 otherwise, same shape as {@code BookingReadServiceImpl#get}). */
@Service
@RequiredArgsConstructor
public class ParentActivityServiceImpl implements ParentActivityService {

	private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");

	private final ParentRepository parentRepository;
	private final BookingRepository bookingRepository;
	private final BookingDutyUpdateRepository bookingDutyUpdateRepository;
	private final MediaRepository mediaRepository;
	private final MedicineScheduleRepository medicineScheduleRepository;
	private final DailyReportRatingRepository dailyReportRatingRepository;
	private final ActivityAlertRepository activityAlertRepository;
	private final GcsPhotoUrlService gcsPhotoUrlService;
	private final PushSenderService pushSenderService;
	private final OutboxEventWriter outboxEventWriter;

	@Override
	@Transactional(readOnly = true)
	public List<TimelineItemResponse> timeline(Long userId, Long bookingId, Long afterId) {
		Booking booking = resolveOwnBooking(userId, bookingId);
		Long after = afterId == null ? 0L : afterId;
		return bookingDutyUpdateRepository.findByBooking_IdAndIdGreaterThanOrderByIdAsc(booking.getId(), after).stream()
				.map(this::toTimelineItem)
				.toList();
	}

	private TimelineItemResponse toTimelineItem(BookingDutyUpdate update) {
		String mediaUrl = update.getMedia() == null ? null : gcsPhotoUrlService.presign(update.getMedia().getGcsKey());
		return new TimelineItemResponse(update.getId(), update.getType(), update.getPayload(), update.getImportance(), update.getNote(), mediaUrl, update.getCreatedAt());
	}

	@Override
	@Transactional(readOnly = true)
	public DailyReportResponse report(Long userId, Long bookingId, LocalDate date) {
		Booking booking = resolveOwnBooking(userId, bookingId);
		LocalDate effectiveDate = date == null ? LocalDate.now(INDIA_ZONE) : date;
		Instant from = effectiveDate.atStartOfDay(INDIA_ZONE).toInstant();
		Instant to = effectiveDate.plusDays(1).atStartOfDay(INDIA_ZONE).toInstant();
		List<BookingDutyUpdate> updates = bookingDutyUpdateRepository.findByBooking_IdAndCreatedAtBetweenOrderByCreatedAtAsc(booking.getId(), from, to);

		long napMinutes = 0;
		boolean ongoingNap = false;
		BookingDutyUpdate pendingNapStart = null;
		int mealCount = 0;
		int diaperCount = 0;
		Map<String, Integer> mealQuality = new LinkedHashMap<>();
		List<String> photoUrls = new ArrayList<>();
		List<String> notes = new ArrayList<>();

		for (BookingDutyUpdate update : updates) {
			switch (update.getType()) {
				case NAP_START -> pendingNapStart = update;
				case NAP_END -> {
					if (pendingNapStart != null) {
						napMinutes += Duration.between(pendingNapStart.getCreatedAt(), update.getCreatedAt()).toMinutes();
						pendingNapStart = null;
					}
				}
				case MEAL -> {
					mealCount++;
					mealQuality.merge(mealQualityBucket(update.getPayload()), 1, Integer::sum);
				}
				case DIAPER -> diaperCount++;
				case PHOTO -> {
					if (update.getMedia() != null) {
						photoUrls.add(gcsPhotoUrlService.presign(update.getMedia().getGcsKey()));
					}
				}
				case VOICE_NOTE, NOTE -> {
					String text = update.getPayload() != null ? update.getPayload() : update.getNote();
					if (text != null) {
						notes.add(text);
					}
				}
				default -> {
					// MEDICINE/DRINK/PLAY/MOOD/INSTRUCTION_DONE don't feed a report section of their own.
				}
			}
		}
		if (pendingNapStart != null) {
			ongoingNap = true;
		}

		// Most-recent-first, capped at 3.
		List<String> recentPhotos = photoUrls.size() <= 3 ? new ArrayList<>(photoUrls) : new ArrayList<>(photoUrls.subList(photoUrls.size() - 3, photoUrls.size()));
		Collections.reverse(recentPhotos);

		// Medicine given/total: no scheduleId link on BookingDutyUpdate (payload is free text), so
		// "given" is a simple case-insensitive substring match of the schedule's name against the
		// day's MEDICINE-type payloads - a deliberately simple heuristic, not an exact dose log.
		List<MedicineSchedule> schedules = medicineScheduleRepository.findByBooking_IdAndActiveTrue(booking.getId());
		List<MedicineStatusResponse> medicineStatuses = new ArrayList<>();
		int givenCount = 0;
		for (MedicineSchedule schedule : schedules) {
			boolean given = updates.stream().anyMatch(update -> update.getType() == DutyUpdateType.MEDICINE && matchesMedicine(update.getPayload(), schedule.getName()));
			if (given) {
				givenCount++;
			}
			medicineStatuses.add(new MedicineStatusResponse(schedule.getId(), schedule.getName(), given));
		}

		Integer ratingStars = dailyReportRatingRepository.findByBooking_IdAndReportDate(booking.getId(), effectiveDate)
				.map(rating -> (int) rating.getStars())
				.orElse(null);

		return new DailyReportResponse(effectiveDate, napMinutes, ongoingNap, mealCount, mealQuality, diaperCount,
				givenCount, schedules.size(), medicineStatuses, recentPhotos, notes, ratingStars);
	}

	private String mealQualityBucket(String payload) {
		if (payload == null || payload.isBlank()) {
			return "UNSPECIFIED";
		}
		String lower = payload.toLowerCase();
		if (lower.contains("full")) {
			return "FULL";
		}
		if (lower.contains("half")) {
			return "HALF";
		}
		if (lower.contains("refus") || lower.contains("skip") || lower.contains("none")) {
			return "REFUSED";
		}
		return "OTHER";
	}

	private boolean matchesMedicine(String payload, String scheduleName) {
		return payload != null && scheduleName != null && payload.toLowerCase().contains(scheduleName.toLowerCase());
	}

	@Override
	@Transactional
	public void rate(Long userId, Long bookingId, DailyReportRatingRequest request) {
		Booking booking = resolveOwnBooking(userId, bookingId);
		DailyReportRating rating = dailyReportRatingRepository.findByBooking_IdAndReportDate(booking.getId(), request.date())
				.orElseGet(() -> DailyReportRating.builder().booking(booking).reportDate(request.date()).build());
		rating.setStars((short) request.stars());
		dailyReportRatingRepository.save(rating);
	}

	@Override
	@Transactional
	public WorriedResponse markWorried(Long userId, Long bookingId) {
		Booking booking = resolveOwnBooking(userId, bookingId);
		Optional<ActivityAlert> existing = activityAlertRepository.findByBooking_IdAndTypeAndStatus(
				booking.getId(), ActivityAlertType.PARENT_WORRIED, ActivityAlertStatus.OPEN);
		if (existing.isPresent()) {
			ActivityAlert alert = existing.get();
			return new WorriedResponse(alert.getId(), alert.getStatus().name());
		}

		ActivityAlert alert = activityAlertRepository.save(ActivityAlert.builder()
				.booking(booking).type(ActivityAlertType.PARENT_WORRIED)
				.note("Parent tapped \"I'm worried\" on the timeline")
				.build());
		if (booking.getNanny() != null) {
			pushSenderService.sendToUser(booking.getNanny().getUser().getId(),
					"The family is worried", "Please check in with an update.");
		}
		outboxEventWriter.write("ActivityAlertRaised",
				new ActivityAlertRaisedPayload(alert.getId(), booking.getId(), alert.getType().name(), alert.getNote()));
		return new WorriedResponse(alert.getId(), alert.getStatus().name());
	}

	@Override
	@Transactional
	public void saveMedia(Long userId, Long bookingId, Long mediaId) {
		Booking booking = resolveOwnBooking(userId, bookingId);
		Media media = mediaRepository.findByIdAndBooking_Id(mediaId, booking.getId())
				.orElseThrow(() -> new MediaNotFoundException("No media found with id " + mediaId + " for this booking"));
		media.setSavedByParent(true);
		mediaRepository.save(media);
		// NOTE: the retention-exemption sweep that would skip deleting a saved_by_parent=true row
		// is deliberately deferred - not built in this pass (see Media#deleteAfter's own javadoc).
	}

	private Booking resolveOwnBooking(Long userId, Long bookingId) {
		Parent parent = parentRepository.findByUserId(userId)
				.orElseThrow(() -> new UserNotFoundException("No parent profile found for this account"));
		return bookingRepository.findByIdAndParentId(bookingId, parent.getId())
				.orElseThrow(() -> new BookingNotFoundException("No booking found with id " + bookingId));
	}

}
