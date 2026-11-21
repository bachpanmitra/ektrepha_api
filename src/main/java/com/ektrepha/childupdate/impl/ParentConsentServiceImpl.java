package com.ektrepha.childupdate.impl;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ektrepha.childupdate.dto.request.ParentConsentUpdateRequest;
import com.ektrepha.childupdate.dto.response.ParentConsentResponse;
import com.ektrepha.childupdate.service.ParentConsentService;
import com.ektrepha.exception.UserNotFoundException;
import com.ektrepha.model.Parent;
import com.ektrepha.model.ParentConsent;
import com.ektrepha.model.ParentConsentPurpose;
import com.ektrepha.repository.ParentConsentRepository;
import com.ektrepha.repository.ParentRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ParentConsentServiceImpl implements ParentConsentService {

	private final ParentRepository parentRepository;
	private final ParentConsentRepository parentConsentRepository;

	@Override
	@Transactional(readOnly = true)
	public List<ParentConsentResponse> list(Long userId) {
		Parent parent = resolveParent(userId);
		Map<ParentConsentPurpose, Boolean> granted = parentConsentRepository.findByParent_Id(parent.getId()).stream()
				.collect(Collectors.toMap(ParentConsent::getPurpose, ParentConsent::isGranted));
		return Arrays.stream(ParentConsentPurpose.values())
				.map(purpose -> new ParentConsentResponse(purpose, granted.getOrDefault(purpose, true)))
				.toList();
	}

	@Override
	@Transactional
	public ParentConsentResponse upsert(Long userId, ParentConsentUpdateRequest request) {
		Parent parent = resolveParent(userId);
		ParentConsent consent = parentConsentRepository.findByParent_IdAndPurpose(parent.getId(), request.purpose())
				.orElseGet(() -> ParentConsent.builder().parent(parent).purpose(request.purpose()).build());
		consent.setGranted(request.granted());
		ParentConsent saved = parentConsentRepository.save(consent);
		return new ParentConsentResponse(saved.getPurpose(), saved.isGranted());
	}

	private Parent resolveParent(Long userId) {
		return parentRepository.findByUserId(userId)
				.orElseThrow(() -> new UserNotFoundException("No parent profile found for this account"));
	}

}
