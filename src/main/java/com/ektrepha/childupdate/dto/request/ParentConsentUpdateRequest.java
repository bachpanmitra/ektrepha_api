package com.ektrepha.childupdate.dto.request;

import com.ektrepha.model.ParentConsentPurpose;

import jakarta.validation.constraints.NotNull;

public record ParentConsentUpdateRequest(@NotNull ParentConsentPurpose purpose, @NotNull Boolean granted) {
}
