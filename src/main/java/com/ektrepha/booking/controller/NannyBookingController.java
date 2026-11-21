package com.ektrepha.booking.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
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
import com.ektrepha.booking.service.NannyBookingService;
import com.ektrepha.exception.ErrorResponse;
import com.ektrepha.model.MediaKind;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** NANNY-role actions on hourly-care bookings: the assigned caregiver's own "Live care" actions - Start/Complete. Caregiver assignment itself lives at the ADMIN-only {@code POST /api/v1/admin/hourly-care/bookings/{id}/assign} (see {@link com.ektrepha.hourlycare.controller.HourlyCareAdminController}); it is not exposed here. Distinct base path from /api/v1/bookings, which is entirely PARENT-scoped. */
@Tag(name = "Nanny Bookings", description = "NANNY-role actions on hourly-care bookings: Live Care start/complete.")
@RestController
@RequestMapping("/api/v1/nanny-bookings")
@RequiredArgsConstructor
public class NannyBookingController {

	private final NannyBookingService nannyBookingService;

	@Operation(summary = "Today's shift", description = "The assigned caregiver's own booking for today, or 200 with an empty body if nothing is assigned.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Today's booking, or nothing assigned"),
			@ApiResponse(responseCode = "401", description = "Missing/invalid bearer token", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
			@ApiResponse(responseCode = "403", description = "Caller is not NANNY-role", content = @Content(schema = @Schema(implementation = ErrorResponse.class))) })
	@GetMapping("/today")
	@PreAuthorize("hasRole('NANNY')")
	public ResponseEntity<NannyTodayBookingResponse> today(Authentication authentication) {
		return ResponseEntity.ok(nannyBookingService.today(userId(authentication)));
	}

	@Operation(summary = "Booking detail", description = "One of the assigned caregiver's own bookings, by id.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Booking detail"),
			@ApiResponse(responseCode = "401", description = "Missing/invalid bearer token", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
			@ApiResponse(responseCode = "403", description = "Caller is not NANNY-role", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No booking with the given id assigned to this caregiver", content = @Content(schema = @Schema(implementation = ErrorResponse.class))) })
	@GetMapping("/{id}")
	@PreAuthorize("hasRole('NANNY')")
	public ResponseEntity<NannyTodayBookingResponse> detail(Authentication authentication,
			@Parameter(description = "Booking id") @PathVariable Long id) {
		return ResponseEntity.ok(nannyBookingService.detail(userId(authentication), id));
	}

	@Operation(summary = "Start live care", description = "Marks the assigned caregiver's shift as started.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Care started"),
			@ApiResponse(responseCode = "401", description = "Missing/invalid bearer token", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
			@ApiResponse(responseCode = "403", description = "Caller is not NANNY-role", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No booking with the given id", content = @Content(schema = @Schema(implementation = ErrorResponse.class))) })
	@PostMapping("/{id}/start")
	@PreAuthorize("hasRole('NANNY')")
	public ResponseEntity<BookingLifecycleResponse> start(Authentication authentication,
			@Parameter(description = "Booking id") @PathVariable Long id) {
		return ResponseEntity.ok(nannyBookingService.startCare(userId(authentication), id));
	}

	@Operation(summary = "Complete live care", description = "Marks the assigned caregiver's shift as completed.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Care completed"),
			@ApiResponse(responseCode = "401", description = "Missing/invalid bearer token", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
			@ApiResponse(responseCode = "403", description = "Caller is not NANNY-role", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No booking with the given id", content = @Content(schema = @Schema(implementation = ErrorResponse.class))) })
	@PostMapping("/{id}/complete")
	@PreAuthorize("hasRole('NANNY')")
	public ResponseEntity<BookingLifecycleResponse> complete(Authentication authentication,
			@Parameter(description = "Booking id") @PathVariable Long id) {
		return ResponseEntity.ok(nannyBookingService.completeCare(userId(authentication), id));
	}

	@Operation(summary = "Care guide", description = "Child care-notes, address, and the parent's masked contact for one of the assigned caregiver's own bookings.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Care guide detail"),
			@ApiResponse(responseCode = "401", description = "Missing/invalid bearer token", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
			@ApiResponse(responseCode = "403", description = "Caller is not NANNY-role", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No booking with the given id assigned to this caregiver", content = @Content(schema = @Schema(implementation = ErrorResponse.class))) })
	@GetMapping("/{id}/care-details")
	@PreAuthorize("hasRole('NANNY')")
	public ResponseEntity<NannyCareDetailsResponse> careDetails(Authentication authentication,
			@Parameter(description = "Booking id") @PathVariable Long id) {
		return ResponseEntity.ok(nannyBookingService.careDetails(userId(authentication), id));
	}

	@Operation(summary = "Roster", description = "This caregiver's bookings overlapping [from, to] (max 62 days), one entry per working day.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Roster entries"),
			@ApiResponse(responseCode = "400", description = "Invalid or too-wide date range", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
			@ApiResponse(responseCode = "401", description = "Missing/invalid bearer token", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
			@ApiResponse(responseCode = "403", description = "Caller is not NANNY-role", content = @Content(schema = @Schema(implementation = ErrorResponse.class))) })
	@GetMapping
	@PreAuthorize("hasRole('NANNY')")
	public ResponseEntity<List<RosterEntryResponse>> roster(Authentication authentication,
			@Parameter(description = "Range start (inclusive)") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@Parameter(description = "Range end (inclusive)") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return ResponseEntity.ok(nannyBookingService.roster(userId(authentication), from, to));
	}

	@Operation(summary = "Submit a stay review", description = "The caregiver's own rating/feedback on a completed stay - one per booking, never editable after submission.")
	@PostMapping("/{id}/review")
	@PreAuthorize("hasRole('NANNY')")
	public ResponseEntity<Void> submitReview(Authentication authentication,
			@Parameter(description = "Booking id") @PathVariable Long id, @Valid @RequestBody NannyStayReviewRequest request) {
		nannyBookingService.submitReview(userId(authentication), id, request);
		return ResponseEntity.ok().build();
	}

	@Operation(summary = "Log a duty update", description = "A free-text note logged during a shift - append-only.")
	@PostMapping("/{id}/updates")
	@PreAuthorize("hasRole('NANNY')")
	public ResponseEntity<DutyUpdateResponse> addDutyUpdate(Authentication authentication,
			@Parameter(description = "Booking id") @PathVariable Long id, @Valid @RequestBody DutyUpdateRequest request) {
		return ResponseEntity.ok(nannyBookingService.addDutyUpdate(userId(authentication), id, request));
	}

	@Operation(summary = "List duty updates", description = "This booking's own duty updates, newest first.")
	@GetMapping("/{id}/updates")
	@PreAuthorize("hasRole('NANNY')")
	public ResponseEntity<List<DutyUpdateResponse>> listDutyUpdates(Authentication authentication,
			@Parameter(description = "Booking id") @PathVariable Long id) {
		return ResponseEntity.ok(nannyBookingService.listDutyUpdates(userId(authentication), id));
	}

	@Operation(summary = "Upload shift media", description = "A photo or voice note captured during the shift - deduped per uploader by content hash.")
	@PostMapping(value = "/{id}/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@PreAuthorize("hasRole('NANNY')")
	public ResponseEntity<MediaUploadResponse> addMedia(Authentication authentication,
			@Parameter(description = "Booking id") @PathVariable Long id,
			@RequestParam("file") MultipartFile file, @RequestParam("kind") MediaKind kind) {
		return ResponseEntity.ok(nannyBookingService.addMedia(userId(authentication), id, file, kind));
	}

	@Operation(summary = "Shift checklist", description = "This booking's shift instructions, in display order.")
	@GetMapping("/{id}/instructions")
	@PreAuthorize("hasRole('NANNY')")
	public ResponseEntity<List<ShiftInstructionResponse>> instructions(Authentication authentication,
			@Parameter(description = "Booking id") @PathVariable Long id) {
		return ResponseEntity.ok(nannyBookingService.instructions(userId(authentication), id));
	}

	@Operation(summary = "Tick a checklist item", description = "Marks one shift instruction done - a no-op if it's already done.")
	@PatchMapping("/{id}/instructions/{instructionId}")
	@PreAuthorize("hasRole('NANNY')")
	public ResponseEntity<ShiftInstructionResponse> toggleInstructionDone(Authentication authentication,
			@Parameter(description = "Booking id") @PathVariable Long id,
			@Parameter(description = "Instruction id") @PathVariable Long instructionId) {
		return ResponseEntity.ok(nannyBookingService.toggleInstructionDone(userId(authentication), id, instructionId));
	}

	private Long userId(Authentication authentication) {
		return Long.valueOf(authentication.getName());
	}

}
