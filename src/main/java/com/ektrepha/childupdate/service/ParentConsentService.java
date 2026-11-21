package com.ektrepha.childupdate.service;

import java.util.List;

import com.ektrepha.childupdate.dto.request.ParentConsentUpdateRequest;
import com.ektrepha.childupdate.dto.response.ParentConsentResponse;

/** Parent consent toggles for what the nanny may capture/share about their child (migration 058's {@code parent_consent}) - the parent side of {@code NannyConsentService}. */
public interface ParentConsentService {

	/** All {@code ParentConsentPurpose} values - {@code granted=true} default for any with no row yet. */
	List<ParentConsentResponse> list(Long userId);

	ParentConsentResponse upsert(Long userId, ParentConsentUpdateRequest request);

}
