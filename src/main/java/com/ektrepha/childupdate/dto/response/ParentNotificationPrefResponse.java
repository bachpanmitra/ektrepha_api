package com.ektrepha.childupdate.dto.response;

import java.time.LocalTime;

import com.ektrepha.model.NotificationMode;

public record ParentNotificationPrefResponse(NotificationMode mode, int digestEveryMin, LocalTime quietFrom, LocalTime quietTo) {
}
