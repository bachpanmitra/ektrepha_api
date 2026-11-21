package com.ektrepha.childupdate.impl;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ektrepha.childupdate.dto.request.ParentNotificationPrefRequest;
import com.ektrepha.childupdate.dto.response.ParentNotificationPrefResponse;
import com.ektrepha.childupdate.service.ParentNotificationPrefService;
import com.ektrepha.exception.UserNotFoundException;
import com.ektrepha.model.Parent;
import com.ektrepha.model.ParentNotificationPref;
import com.ektrepha.repository.ParentNotificationPrefRepository;
import com.ektrepha.repository.ParentRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ParentNotificationPrefServiceImpl implements ParentNotificationPrefService {

	private final ParentRepository parentRepository;
	private final ParentNotificationPrefRepository parentNotificationPrefRepository;

	@Override
	@Transactional
	public ParentNotificationPrefResponse getOrCreate(Long userId) {
		Parent parent = resolveParent(userId);
		ParentNotificationPref pref = parentNotificationPrefRepository.findByParent_Id(parent.getId())
				.orElseGet(() -> parentNotificationPrefRepository.save(ParentNotificationPref.builder().parent(parent).build()));
		return toResponse(pref);
	}

	@Override
	@Transactional
	public ParentNotificationPrefResponse upsert(Long userId, ParentNotificationPrefRequest request) {
		Parent parent = resolveParent(userId);
		ParentNotificationPref pref = parentNotificationPrefRepository.findByParent_Id(parent.getId())
				.orElseGet(() -> ParentNotificationPref.builder().parent(parent).build());
		pref.setMode(request.mode());
		pref.setDigestEveryMin(request.digestEveryMin());
		pref.setQuietFrom(request.quietFrom());
		pref.setQuietTo(request.quietTo());
		return toResponse(parentNotificationPrefRepository.save(pref));
	}

	private ParentNotificationPrefResponse toResponse(ParentNotificationPref pref) {
		return new ParentNotificationPrefResponse(pref.getMode(), pref.getDigestEveryMin(), pref.getQuietFrom(), pref.getQuietTo());
	}

	private Parent resolveParent(Long userId) {
		return parentRepository.findByUserId(userId)
				.orElseThrow(() -> new UserNotFoundException("No parent profile found for this account"));
	}

}
