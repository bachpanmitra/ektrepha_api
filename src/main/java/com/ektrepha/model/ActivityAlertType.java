package com.ektrepha.model;

/** {@code activity_alert.type} (migration 058) — the escalation types Live Parent Updates adds; SOS and missed check-in already have their own separate flows. */
public enum ActivityAlertType {

	PARENT_WORRIED,
	MEDICINE_MISSED,
	SILENCE,
	LONG_SLEEP

}
