package com.ektrepha.childupdate.dto.request;

import java.time.LocalTime;

import com.ektrepha.model.NotificationMode;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** A full replace (PUT) of the parent's Live Parent Updates push preferences - quietFrom/quietTo may both be null (no quiet hours set). */
public record ParentNotificationPrefRequest(
		@NotNull NotificationMode mode,
		@NotNull @Positive Integer digestEveryMin,
		LocalTime quietFrom,
		LocalTime quietTo) {
}
