package com.ektrepha.booking.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.web.multipart.MultipartFile;

import com.ektrepha.booking.dto.request.DutyUpdateRequest;
import com.ektrepha.booking.dto.request.NannyStayReviewRequest;
import com.ektrepha.booking.dto.response.BookingLifecycleResponse;
import com.ektrepha.booking.dto.response.DutyUpdateResponse;
import com.ektrepha.booking.dto.response.MediaUploadResponse;
import com.ektrepha.booking.dto.response.NannyCareDetailsResponse;
import com.ektrepha.booking.dto.response.NannyTodayBookingResponse;
import com.ektrepha.booking.dto.response.RosterEntryResponse;
import com.ektrepha.booking.dto.response.ShiftInstructionResponse;
import com.ektrepha.model.MediaKind;

/** The assigned caregiver's own view of one booking's lifecycle - "Live care"'s Start/Complete actions, distinct from the parent-facing {@link BookingWriteService}. */
public interface NannyBookingService {

	/** The nanny app's Home screen "today's shift" card - null if nothing is assigned to this caregiver today. */
	NannyTodayBookingResponse today(Long userId);

	/** One booking's detail, scoped to the assigned caregiver — 404 if this booking isn't theirs. */
	NannyTodayBookingResponse detail(Long userId, Long bookingId);

	BookingLifecycleResponse startCare(Long userId, Long bookingId);

	BookingLifecycleResponse completeCare(Long userId, Long bookingId);

	/** The "Care guide" screen (API Map rows 12-13) — child care-notes, address, and the parent's masked contact for one of the caregiver's own bookings. */
	NannyCareDetailsResponse careDetails(Long userId, Long bookingId);

	/** The nanny app's Roster screen (API Map row 29) — this caregiver's bookings overlapping [from, to] (max 62 days), one entry per working day. */
	List<RosterEntryResponse> roster(Long userId, LocalDate from, LocalDate to);

	/** The nanny's own rating/feedback on a completed stay — one per booking, never editable after submission. */
	void submitReview(Long userId, Long bookingId, NannyStayReviewRequest request);

	/**
	 * A duty update logged during a shift - the original free-text note, or (migration 058) a
	 * structured one-tap activity. Idempotent on {@code clientUpdateId} for the nanny app's
	 * offline retry queue - a duplicate retry returns the already-saved row instead of inserting a
	 * second one.
	 */
	DutyUpdateResponse addDutyUpdate(Long userId, Long bookingId, DutyUpdateRequest request);

	/** This booking's own duty updates, newest first - lets the nanny app derive state (e.g. a nap in progress) from the server rather than its own client-only tracking. */
	List<DutyUpdateResponse> listDutyUpdates(Long userId, Long bookingId);

	/** Uploads a photo/voice attachment for this booking - deduped by content hash per uploader. */
	MediaUploadResponse addMedia(Long userId, Long bookingId, MultipartFile file, MediaKind kind);

	/** This booking's shift checklist, in display order. */
	List<ShiftInstructionResponse> instructions(Long userId, Long bookingId);

	/** Ticks one checklist item done - a no-op if it's already done; only the not-done→done transition also writes a timeline row. */
	ShiftInstructionResponse toggleInstructionDone(Long userId, Long bookingId, Long instructionId);

}
