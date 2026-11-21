package com.ektrepha.childupdate.dto.response;

/** Whether one active {@code MedicineSchedule} was given today - derived by simple payload-string-match against MEDICINE-type duty updates, not stored. */
public record MedicineStatusResponse(Long scheduleId, String name, boolean given) {
}
