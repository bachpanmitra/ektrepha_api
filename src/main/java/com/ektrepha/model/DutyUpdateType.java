package com.ektrepha.model;

/**
 * {@code booking_duty_update.type} (migration 058) — the one-tap activity kinds the nanny app logs
 * during a shift, plus the original free-text {@link #NOTE} (the column's default/back-fill value).
 * Stored as its own name (STRING-backed, not a {@link CodedEnum}) since the column is a plain
 * {@code VARCHAR(20)}, not a SMALLINT.
 */
public enum DutyUpdateType {

	MEAL,
	DRINK,
	NAP_START,
	NAP_END,
	DIAPER,
	PLAY,
	MEDICINE,
	MOOD,
	PHOTO,
	VOICE_NOTE,
	INSTRUCTION_DONE,
	NOTE

}
