package com.ektrepha.booking.dto.request;

import java.util.UUID;

import com.ektrepha.model.DutyUpdateType;
import com.ektrepha.model.UpdateImportance;

import jakarta.validation.constraints.Size;

/**
 * {@code text} is still the original free-text note - required for a plain {@code NOTE} (the
 * default when {@code type} is omitted), but deliberately not {@code @NotBlank} any more since a
 * one-tap activity (e.g. {@code type=MEAL}) carries its value in {@code payload} instead and may
 * have no free text at all.
 */
public record DutyUpdateRequest(
		@Size(max = 1000) String text,
		DutyUpdateType type,
		@Size(max = 1000) String payload,
		UpdateImportance importance,
		UUID clientUpdateId,
		Long mediaId) {
}
