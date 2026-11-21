package com.ektrepha.childupdate.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ektrepha.childupdate.dto.request.ParentNotificationPrefRequest;
import com.ektrepha.childupdate.dto.response.ParentNotificationPrefResponse;
import com.ektrepha.childupdate.service.ParentNotificationPrefService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/parents/me/activity-notification-prefs")
@RequiredArgsConstructor
public class ParentNotificationPrefController {

	private final ParentNotificationPrefService parentNotificationPrefService;

	@GetMapping
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<ParentNotificationPrefResponse> get(Authentication authentication) {
		return ResponseEntity.ok(parentNotificationPrefService.getOrCreate(userId(authentication)));
	}

	@PutMapping
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<ParentNotificationPrefResponse> update(Authentication authentication, @Valid @RequestBody ParentNotificationPrefRequest request) {
		return ResponseEntity.ok(parentNotificationPrefService.upsert(userId(authentication), request));
	}

	private Long userId(Authentication authentication) {
		return Long.valueOf(authentication.getName());
	}

}
