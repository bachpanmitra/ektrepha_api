package com.ektrepha.childupdate.dto.response;

import java.time.Instant;

import com.ektrepha.model.DutyUpdateType;
import com.ektrepha.model.UpdateImportance;

public record TimelineItemResponse(
		Long id,
		DutyUpdateType type,
		String payload,
		UpdateImportance importance,
		String note,
		String mediaUrl,
		Instant createdAt) {
}
