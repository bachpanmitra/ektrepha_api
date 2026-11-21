package com.ektrepha.booking.dto.response;

import com.ektrepha.model.MediaKind;

/** {@code url} is always freshly presigned - never the raw GCS key. */
public record MediaUploadResponse(Long id, MediaKind kind, String url) {
}
