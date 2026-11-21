package com.ektrepha.childupdate.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ektrepha.childupdate.dto.request.ParentConsentUpdateRequest;
import com.ektrepha.childupdate.dto.response.ParentConsentResponse;
import com.ektrepha.childupdate.service.ParentConsentService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/parents/me/consents")
@RequiredArgsConstructor
public class ParentConsentController {

	private final ParentConsentService parentConsentService;

	@GetMapping
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<List<ParentConsentResponse>> list(Authentication authentication) {
		return ResponseEntity.ok(parentConsentService.list(userId(authentication)));
	}

	@PutMapping
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<ParentConsentResponse> upsert(Authentication authentication, @Valid @RequestBody ParentConsentUpdateRequest request) {
		return ResponseEntity.ok(parentConsentService.upsert(userId(authentication), request));
	}

	private Long userId(Authentication authentication) {
		return Long.valueOf(authentication.getName());
	}

}
