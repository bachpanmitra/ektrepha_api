package com.ektrepha.caremanager.event;

/**
 * {@code outbox_events.type = "ActivityAlertRaised"} — Live Parent Updates' own escalation types
 * (PARENT_WORRIED, MEDICINE_MISSED, SILENCE, LONG_SLEEP; see {@code ActivityAlertType}) raised on a
 * booking. {@code type}/{@code note} are carried as plain strings (the alert's own enum name and
 * free-text note) rather than re-importing {@code com.ektrepha.model} types into this event
 * package, matching {@code ComplaintRaisedPayload}'s own flat-primitives style.
 */
public record ActivityAlertRaisedPayload(Long alertId, Long bookingId, String type, String note) {
}
