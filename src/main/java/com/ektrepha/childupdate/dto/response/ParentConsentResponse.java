package com.ektrepha.childupdate.dto.response;

import com.ektrepha.model.ParentConsentPurpose;

/** {@code granted} defaults true for any purpose with no row yet - matches the migration's own {@code DEFAULT true}. */
public record ParentConsentResponse(ParentConsentPurpose purpose, boolean granted) {
}
