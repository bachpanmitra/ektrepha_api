package com.ektrepha.childupdate.service;

import java.time.LocalDate;
import java.util.List;

import com.ektrepha.childupdate.dto.request.DailyReportRatingRequest;
import com.ektrepha.childupdate.dto.response.DailyReportResponse;
import com.ektrepha.childupdate.dto.response.TimelineItemResponse;
import com.ektrepha.childupdate.dto.response.WorriedResponse;

/** The parent-facing counterpart to the nanny app's duty-update logging (migration 058) - timeline, end-of-day report, the "I'm worried" escalation, and saving a shared photo/voice note. */
public interface ParentActivityService {

	/** Every duty update after {@code afterId}, oldest-first - the timeline's cursor pagination. */
	List<TimelineItemResponse> timeline(Long userId, Long bookingId, Long afterId);

	/** One calendar day's aggregated report, defaulting to today when {@code date} is null. */
	DailyReportResponse report(Long userId, Long bookingId, LocalDate date);

	/** Upserts the 5-star rating for one day's report. */
	void rate(Long userId, Long bookingId, DailyReportRatingRequest request);

	/** Idempotent - returns the already-OPEN alert's id if the parent already tapped "I'm worried" for this booking. */
	WorriedResponse markWorried(Long userId, Long bookingId);

	/** Marks a shared media item as kept by the parent - exempting it from a future retention sweep (not built in this pass). */
	void saveMedia(Long userId, Long bookingId, Long mediaId);

}
