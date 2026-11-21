package com.ektrepha.booking.impl;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.ektrepha.booking.dto.request.DutyUpdateRequest;
import com.ektrepha.booking.dto.request.NannyStayReviewRequest;
import com.ektrepha.booking.dto.response.BookingLifecycleResponse;
import com.ektrepha.booking.dto.response.ChildSummary;
import com.ektrepha.booking.dto.response.DutyUpdateResponse;
import com.ektrepha.booking.dto.response.MediaUploadResponse;
import com.ektrepha.booking.dto.response.NannyCareDetailsResponse;
import com.ektrepha.booking.dto.response.NannyTodayBookingResponse;
import com.ektrepha.booking.dto.response.RosterEntryResponse;
import com.ektrepha.booking.dto.response.ShiftInstructionResponse;
import com.ektrepha.booking.dto.response.TodayAttendanceSummary;
import com.ektrepha.booking.service.NannyBookingService;
import com.ektrepha.child.AgeDisplay;
import com.ektrepha.child.dto.response.CareNotes;
import com.ektrepha.child.service.ChildService;
import com.ektrepha.exception.BookingNotFoundException;
import com.ektrepha.exception.DuplicateStayReviewException;
import com.ektrepha.exception.InvalidBookingTransitionException;
import com.ektrepha.exception.InvalidPhotoException;
import com.ektrepha.exception.MediaNotFoundException;
import com.ektrepha.exception.UserNotFoundException;
import com.ektrepha.model.Booking;
import com.ektrepha.model.BookingDutyUpdate;
import com.ektrepha.model.BookingFrequency;
import com.ektrepha.model.BookingStatus;
import com.ektrepha.model.DutyUpdateType;
import com.ektrepha.model.Media;
import com.ektrepha.model.MediaKind;
import com.ektrepha.model.Nanny;
import com.ektrepha.model.NannyStayReview;
import com.ektrepha.model.ShiftInstruction;
import com.ektrepha.model.UpdateImportance;
import com.ektrepha.parent.impl.AddressResponseMapper;
import com.ektrepha.repository.BookingAttendanceRepository;
import com.ektrepha.repository.BookingDutyUpdateRepository;
import com.ektrepha.repository.BookingRepository;
import com.ektrepha.repository.LeaveRequestRepository;
import com.ektrepha.repository.MediaRepository;
import com.ektrepha.repository.NannyRepository;
import com.ektrepha.repository.NannyStayReviewRepository;
import com.ektrepha.repository.ShiftInstructionRepository;
import com.ektrepha.storage.GcsPhotoUrlService;
import com.ektrepha.notification.service.PushSenderService;
import com.ektrepha.util.PhoneMasker;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The caregiver-side counterpart to the parent's read/write booking APIs - drives the "Live care"
 * screen's status by moving a booking CONFIRMED -&gt; IN_PROGRESS -&gt; COMPLETED. Applies to any
 * assigned booking regardless of which flow created it (nanny-first or hourly-care pay-first);
 * this transition previously had no API at all, so bookings here got stuck at CONFIRMED forever.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NannyBookingServiceImpl implements NannyBookingService {

	private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");
	private static final List<BookingStatus> TODAY_STATUSES = List.of(BookingStatus.CONFIRMED, BookingStatus.IN_PROGRESS);
	private static final List<BookingStatus> ROSTER_STATUSES = List.of(BookingStatus.CONFIRMED, BookingStatus.IN_PROGRESS, BookingStatus.COMPLETED);
	private static final long ROSTER_MAX_RANGE_DAYS = 62;
	private static final Set<String> ALLOWED_PHOTO_CONTENT_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
	private static final Set<String> ALLOWED_VOICE_CONTENT_TYPES = Set.of("audio/mp4", "audio/mpeg", "audio/wav", "audio/aac");

	private final NannyRepository nannyRepository;
	private final BookingRepository bookingRepository;
	private final BookingAttendanceRepository bookingAttendanceRepository;
	private final LeaveRequestRepository leaveRequestRepository;
	private final AddressResponseMapper addressResponseMapper;
	private final ChildService childService;
	private final NannyStayReviewRepository nannyStayReviewRepository;
	private final BookingDutyUpdateRepository bookingDutyUpdateRepository;
	private final MediaRepository mediaRepository;
	private final ShiftInstructionRepository shiftInstructionRepository;
	private final GcsPhotoUrlService gcsPhotoUrlService;
	private final PushSenderService pushSenderService;

	@Override
	@Transactional(readOnly = true)
	public NannyTodayBookingResponse today(Long userId) {
		Nanny nanny = nannyRepository.findByUserId(userId)
				.orElseThrow(() -> new UserNotFoundException("No nanny profile found for this account"));

		LocalDate today = LocalDate.now(INDIA_ZONE);
		Instant dayStart = today.atStartOfDay(INDIA_ZONE).toInstant();
		Instant dayEnd = today.plusDays(1).atStartOfDay(INDIA_ZONE).toInstant();

		List<Booking> todayBookings = bookingRepository.findByNannyIdAndWindow(nanny.getId(), TODAY_STATUSES, dayStart, dayEnd);
		if (todayBookings.isEmpty()) {
			return null;
		}
		return toResponse(todayBookings.get(0));
	}

	@Override
	@Transactional(readOnly = true)
	public NannyTodayBookingResponse detail(Long userId, Long bookingId) {
		return toResponse(resolveOwnBooking(userId, bookingId));
	}

	@Override
	@Transactional
	public BookingLifecycleResponse startCare(Long userId, Long bookingId) {
		Booking booking = resolveOwnBooking(userId, bookingId);
		if (booking.getStatus() != BookingStatus.CONFIRMED) {
			throw new InvalidBookingTransitionException("Care can only be started from a CONFIRMED booking");
		}
		booking.setStatus(BookingStatus.IN_PROGRESS);
		bookingRepository.save(booking);
		log.info("Care started: bookingId={}, nannyId={}", booking.getId(), booking.getNanny().getId());
		return new BookingLifecycleResponse(booking.getId(), booking.getStatus().name());
	}

	@Override
	@Transactional
	public BookingLifecycleResponse completeCare(Long userId, Long bookingId) {
		Booking booking = resolveOwnBooking(userId, bookingId);
		if (booking.getStatus() != BookingStatus.IN_PROGRESS) {
			throw new InvalidBookingTransitionException("Care can only be completed from an IN_PROGRESS booking");
		}
		booking.setStatus(BookingStatus.COMPLETED);
		bookingRepository.save(booking);
		log.info("Care completed: bookingId={}, nannyId={}", booking.getId(), booking.getNanny().getId());
		return new BookingLifecycleResponse(booking.getId(), booking.getStatus().name());
	}

	@Override
	@Transactional(readOnly = true)
	public NannyCareDetailsResponse careDetails(Long userId, Long bookingId) {
		Booking booking = resolveOwnBooking(userId, bookingId);
		ChildSummary child = booking.getChild() == null ? null
				: new ChildSummary(booking.getChild().getId(), booking.getChild().getFirstName(),
						AgeDisplay.of(booking.getChild().getDob(), LocalDate.now(INDIA_ZONE)));
		CareNotes careNotes = booking.getChild() == null ? null : childService.careNotesByChildId(booking.getChild().getId());
		String parentName = booking.getParent().getFirstName()
				+ (booking.getParent().getLastName() == null ? "" : " " + booking.getParent().getLastName());
		return new NannyCareDetailsResponse(child,
				careNotes == null ? null : careNotes.allergies(),
				careNotes == null ? null : careNotes.medicalNotes(),
				careNotes == null ? null : careNotes.routine(),
				careNotes == null ? null : careNotes.comfort(),
				careNotes == null ? null : careNotes.doNot(),
				addressResponseMapper.toResponse(booking.getAddress()),
				parentName,
				maskedParentPhone(booking));
	}

	@Override
	@Transactional(readOnly = true)
	public List<RosterEntryResponse> roster(Long userId, LocalDate from, LocalDate to) {
		if (from.isAfter(to) || ChronoUnit.DAYS.between(from, to) > ROSTER_MAX_RANGE_DAYS) {
			throw new IllegalArgumentException("Date range must be valid and at most " + ROSTER_MAX_RANGE_DAYS + " days");
		}
		Nanny nanny = nannyRepository.findByUserId(userId)
				.orElseThrow(() -> new UserNotFoundException("No nanny profile found for this account"));
		Instant rangeStart = from.atStartOfDay(INDIA_ZONE).toInstant();
		Instant rangeEnd = to.plusDays(1).atStartOfDay(INDIA_ZONE).toInstant();

		List<Booking> bookings = bookingRepository.findByNannyIdAndRange(nanny.getId(), ROSTER_STATUSES, rangeStart, rangeEnd);
		return bookings.stream().map(booking -> toRosterEntry(nanny, booking)).toList();
	}

	private RosterEntryResponse toRosterEntry(Nanny nanny, Booking booking) {
		LocalDate date = LocalDate.ofInstant(booking.getStartTime(), INDIA_ZONE);
		String dayStatus = leaveRequestRepository.existsApprovedForNannyAndDate(nanny.getId(), date) ? "LEAVE" : "WORKING";
		String bookingType = switch (booking.getFrequency()) {
			case REPEAT_DAILY -> "LIVE_IN";
			case REPEAT_MONTHLY -> "MONTHLY";
			case ONE_TIME, REPEAT_WEEKLY -> "HOURLY";
		};
		String recipientName = booking.getChild() == null ? null : booking.getChild().getFirstName();
		String attendanceStatus = bookingAttendanceRepository.findByBookingIdAndAttendanceDate(booking.getId(), date)
				.map(row -> row.getStatus().name())
				.orElse(null);
		return new RosterEntryResponse(booking.getId(), date, dayStatus, booking.getStartTime(), booking.getEndTime(),
				bookingType, booking.getServiceType().getCode(), recipientName, attendanceStatus);
	}

	private NannyTodayBookingResponse toResponse(Booking booking) {
		ChildSummary child = booking.getChild() == null ? null
				: new ChildSummary(booking.getChild().getId(), booking.getChild().getFirstName(),
						AgeDisplay.of(booking.getChild().getDob(), LocalDate.now(INDIA_ZONE)));
		TodayAttendanceSummary todayAttendance = bookingAttendanceRepository
				.findByBookingIdAndAttendanceDate(booking.getId(), LocalDate.now(INDIA_ZONE))
				.map(row -> new TodayAttendanceSummary(row.getAttendanceDate(), row.getStatus().name(), row.getCheckedInAt(), row.getCheckedOutAt()))
				.orElse(null);
		return new NannyTodayBookingResponse(booking.getId(), booking.getStatus().name(), child, booking.getStartTime(), booking.getEndTime(),
				addressResponseMapper.toResponse(booking.getAddress()), booking.getCareNotes(), todayAttendance, maskedParentPhone(booking));
	}

	// Same CONFIRMED/IN_PROGRESS gate as the parent-facing GET /bookings/{id}/contact endpoint
	// (TODAY_STATUSES) — the nanny app never sees the parent's real number, masked or not, before
	// the booking is actually confirmed.
	private String maskedParentPhone(Booking booking) {
		if (!TODAY_STATUSES.contains(booking.getStatus())) {
			return null;
		}
		return PhoneMasker.mask(booking.getParent().getUser().getPhone());
	}

	@Override
	@Transactional
	public void submitReview(Long userId, Long bookingId, NannyStayReviewRequest request) {
		Booking booking = resolveOwnBooking(userId, bookingId);
		if (nannyStayReviewRepository.existsByBookingId(booking.getId())) {
			throw new DuplicateStayReviewException("This stay has already been reviewed");
		}
		nannyStayReviewRepository.save(NannyStayReview.builder()
				.booking(booking).nanny(booking.getNanny()).stars(request.stars())
				.tags(request.tags() == null ? List.of() : request.tags())
				.privateNote(request.privateNote())
				.build());
	}

	@Override
	@Transactional
	public DutyUpdateResponse addDutyUpdate(Long userId, Long bookingId, DutyUpdateRequest request) {
		Booking booking = resolveOwnBooking(userId, bookingId);

		if (request.clientUpdateId() != null) {
			Optional<BookingDutyUpdate> existing = bookingDutyUpdateRepository.findByBooking_IdAndClientUpdateId(booking.getId(), request.clientUpdateId());
			if (existing.isPresent()) {
				return toDutyUpdateResponse(existing.get());
			}
		}

		Media media = null;
		if (request.mediaId() != null) {
			media = mediaRepository.findByIdAndBooking_Id(request.mediaId(), booking.getId())
					.orElseThrow(() -> new MediaNotFoundException("No media found with id " + request.mediaId() + " for this booking"));
		}

		DutyUpdateType type = request.type() == null ? DutyUpdateType.NOTE : request.type();
		UpdateImportance importance = request.importance() == null ? UpdateImportance.NORMAL : request.importance();

		BookingDutyUpdate saved = bookingDutyUpdateRepository.save(BookingDutyUpdate.builder()
				.booking(booking).nanny(booking.getNanny()).note(request.text())
				.type(type).payload(request.payload()).importance(importance)
				.clientUpdateId(request.clientUpdateId()).media(media)
				.build());

		if (importance == UpdateImportance.IMPORTANT || importance == UpdateImportance.CRITICAL) {
			notifyParentOfUpdate(booking, saved);
		}
		return toDutyUpdateResponse(saved);
	}

	// Short, deliberately non-alarming push copy derived from the update's type - the parent sees
	// the real detail (payload/note) in the app's timeline, not in the notification itself.
	private void notifyParentOfUpdate(Booking booking, BookingDutyUpdate update) {
		String childName = booking.getChild() == null ? "your little one" : booking.getChild().getFirstName();
		String title = switch (update.getType()) {
			case MEDICINE -> "Medicine given";
			case MOOD -> "An update about " + childName;
			case NAP_START -> "Nap started";
			case NAP_END -> "Nap ended";
			case MEAL -> "Mealtime update";
			case DRINK -> "Drink update";
			case DIAPER -> "Diaper changed";
			case PLAY -> "Playtime update";
			case PHOTO -> "New photo from the shift";
			case VOICE_NOTE -> "New voice note from the shift";
			case INSTRUCTION_DONE -> "A checklist item was completed";
			case NOTE -> "An update about " + childName;
		};
		String body = update.getPayload() != null ? update.getPayload() : (update.getNote() != null ? update.getNote() : title);
		pushSenderService.sendToUser(booking.getParent().getUser().getId(), title, body);
	}

	private DutyUpdateResponse toDutyUpdateResponse(BookingDutyUpdate update) {
		String mediaUrl = update.getMedia() == null ? null : gcsPhotoUrlService.presign(update.getMedia().getGcsKey());
		return new DutyUpdateResponse(update.getId(), update.getType(), update.getPayload(), update.getImportance(),
				update.getNote(), mediaUrl, update.getCreatedAt());
	}

	@Override
	@Transactional(readOnly = true)
	public List<DutyUpdateResponse> listDutyUpdates(Long userId, Long bookingId) {
		Booking booking = resolveOwnBooking(userId, bookingId);
		return bookingDutyUpdateRepository.findByBooking_IdOrderByCreatedAtDesc(booking.getId()).stream()
				.map(this::toDutyUpdateResponse).toList();
	}

	@Override
	@Transactional
	public MediaUploadResponse addMedia(Long userId, Long bookingId, MultipartFile file, MediaKind kind) {
		Booking booking = resolveOwnBooking(userId, bookingId);
		if (file == null || file.isEmpty()) {
			throw new InvalidPhotoException("No file was uploaded");
		}
		String contentType = file.getContentType();
		Set<String> allowed = kind == MediaKind.PHOTO ? ALLOWED_PHOTO_CONTENT_TYPES : ALLOWED_VOICE_CONTENT_TYPES;
		if (contentType == null || !allowed.contains(contentType)) {
			throw new InvalidPhotoException(kind == MediaKind.PHOTO
					? "Photo must be a JPEG, PNG, or WEBP image"
					: "Voice note must be an MP4, MPEG, WAV, or AAC audio file");
		}

		byte[] bytes;
		try {
			bytes = file.getBytes();
		} catch (IOException e) {
			throw new InvalidPhotoException("Could not read the uploaded file");
		}
		String sha256 = sha256Hex(bytes);

		Optional<Media> existing = mediaRepository.findByUploadedByIdAndSha256(userId, sha256);
		if (existing.isPresent()) {
			// Same uploader, same bytes (e.g. the offline retry queue resending) - dedup to the
			// existing GCS object/row instead of uploading a second copy.
			Media media = existing.get();
			return new MediaUploadResponse(media.getId(), media.getKind(), gcsPhotoUrlService.presign(media.getGcsKey()));
		}

		String key = "bookings/%d/media/%s%s".formatted(bookingId, UUID.randomUUID(), extensionFor(contentType));
		gcsPhotoUrlService.upload(key, bytes, contentType);

		Media media = mediaRepository.save(Media.builder()
				.booking(booking).kind(kind).gcsKey(key).sha256(sha256).uploadedBy(booking.getNanny().getUser())
				.build());
		return new MediaUploadResponse(media.getId(), media.getKind(), gcsPhotoUrlService.presign(media.getGcsKey()));
	}

	private String extensionFor(String contentType) {
		return switch (contentType) {
			case "image/png" -> ".png";
			case "image/webp" -> ".webp";
			case "image/jpeg" -> ".jpg";
			case "audio/mpeg" -> ".mp3";
			case "audio/wav" -> ".wav";
			case "audio/aac" -> ".aac";
			default -> ".m4a"; // audio/mp4
		};
	}

	private String sha256Hex(byte[] bytes) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(bytes));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 not available", e);
		}
	}

	@Override
	@Transactional(readOnly = true)
	public List<ShiftInstructionResponse> instructions(Long userId, Long bookingId) {
		Booking booking = resolveOwnBooking(userId, bookingId);
		return shiftInstructionRepository.findByBooking_IdOrderBySortOrderAsc(booking.getId()).stream()
				.map(instruction -> new ShiftInstructionResponse(instruction.getId(), instruction.getText(), instruction.getDoneAt() != null))
				.toList();
	}

	@Override
	@Transactional
	public ShiftInstructionResponse toggleInstructionDone(Long userId, Long bookingId, Long instructionId) {
		Booking booking = resolveOwnBooking(userId, bookingId);
		ShiftInstruction instruction = shiftInstructionRepository.findByIdAndBooking_Id(instructionId, booking.getId())
				.orElseThrow(() -> new BookingNotFoundException("No instruction found with id " + instructionId + " for this booking"));
		if (instruction.getDoneAt() == null) {
			instruction.setDoneAt(Instant.now());
			shiftInstructionRepository.save(instruction);
			// Timeline visibility for the parent - a separate row from this checklist's own doneAt.
			bookingDutyUpdateRepository.save(BookingDutyUpdate.builder()
					.booking(booking).nanny(booking.getNanny())
					.type(DutyUpdateType.INSTRUCTION_DONE).payload(instruction.getText())
					.importance(UpdateImportance.NORMAL)
					.build());
		}
		return new ShiftInstructionResponse(instruction.getId(), instruction.getText(), instruction.getDoneAt() != null);
	}

	private Booking resolveOwnBooking(Long userId, Long bookingId) {
		Nanny nanny = nannyRepository.findByUserId(userId)
				.orElseThrow(() -> new UserNotFoundException("No nanny profile found for this account"));
		return bookingRepository.findByIdAndNannyId(bookingId, nanny.getId())
				.orElseThrow(() -> new BookingNotFoundException("No booking found with id " + bookingId));
	}

}
