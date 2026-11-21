package com.ektrepha.booking.dto.response;

import java.time.Instant;

import com.ektrepha.model.DutyUpdateType;
import com.ektrepha.model.UpdateImportance;

// Field names/order match com.ektrepha.childupdate.dto.response.TimelineItemResponse (the
// parent-side equivalent) deliberately - both the nanny app's getDutyUpdates/logActivity and the
// parent app's timeline are written against this exact shape.
public record DutyUpdateResponse(
		Long id,
		DutyUpdateType type,
		String payload,
		UpdateImportance importance,
		String note,
		String mediaUrl,
		Instant createdAt) {
}
