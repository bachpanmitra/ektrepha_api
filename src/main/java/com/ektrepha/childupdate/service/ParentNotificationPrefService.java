package com.ektrepha.childupdate.service;

import com.ektrepha.childupdate.dto.request.ParentNotificationPrefRequest;
import com.ektrepha.childupdate.dto.response.ParentNotificationPrefResponse;

/** How often a parent wants Live Parent Updates pushes (migration 058's {@code parent_notification_pref}) - distinct from the per-category channel toggles elsewhere in the app. */
public interface ParentNotificationPrefService {

	/** Creates a default {@code mode=EVERY} row on first read - there is never a "no prefs yet" case for the client. */
	ParentNotificationPrefResponse getOrCreate(Long userId);

	ParentNotificationPrefResponse upsert(Long userId, ParentNotificationPrefRequest request);

}
