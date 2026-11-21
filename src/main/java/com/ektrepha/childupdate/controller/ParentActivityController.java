package com.ektrepha.childupdate.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ektrepha.childupdate.dto.request.DailyReportRatingRequest;
import com.ektrepha.childupdate.dto.response.DailyReportResponse;
import com.ektrepha.childupdate.dto.response.TimelineItemResponse;
import com.ektrepha.childupdate.dto.response.WorriedResponse;
import com.ektrepha.childupdate.service.ParentActivityService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** PARENT-role Live Parent Updates: the duty-update timeline, end-of-day report, "I'm worried" escalation, and saving a shared photo/voice note - all scoped to the caller's own booking (see {@link com.ektrepha.booking.controller.BookingReadController}). */
@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
public class ParentActivityController {

	private final ParentActivityService parentActivityService;

	@GetMapping("/{id}/timeline")
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<List<TimelineItemResponse>> timeline(Authentication authentication, @PathVariable Long id,
			@RequestParam(defaultValue = "0") Long after) {
		return ResponseEntity.ok(parentActivityService.timeline(userId(authentication), id, after));
	}

	@GetMapping("/{id}/report")
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<DailyReportResponse> report(Authentication authentication, @PathVariable Long id,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
		return ResponseEntity.ok(parentActivityService.report(userId(authentication), id, date));
	}

	@PostMapping("/{id}/report/rating")
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<Void> rate(Authentication authentication, @PathVariable Long id, @Valid @RequestBody DailyReportRatingRequest request) {
		parentActivityService.rate(userId(authentication), id, request);
		return ResponseEntity.ok().build();
	}

	@PostMapping("/{id}/worried")
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<WorriedResponse> worried(Authentication authentication, @PathVariable Long id) {
		return ResponseEntity.ok(parentActivityService.markWorried(userId(authentication), id));
	}

	@PostMapping("/{id}/media/{mediaId}/save")
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<Void> saveMedia(Authentication authentication, @PathVariable Long id, @PathVariable Long mediaId) {
		parentActivityService.saveMedia(userId(authentication), id, mediaId);
		return ResponseEntity.ok().build();
	}

	private Long userId(Authentication authentication) {
		return Long.valueOf(authentication.getName());
	}

}
