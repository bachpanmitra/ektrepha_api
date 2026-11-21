--liquibase formatted sql

--changeset ektrepha:58
-- Live Parent Updates: structured one-tap activity logging during a shift, built on top of the
-- existing free-text booking_duty_update (migration 057) rather than a parallel table, plus
-- parent-facing timeline/report/consent/notification-prefs and a small new activity_alert table
-- for the escalation types this feature adds. Existing check-in/out (booking_attendance,
-- migration 047), geofence, trip/ETA (nanny_location/booking_event, migration 051) and SOS
-- (com.ektrepha.workforce) are untouched and reused as-is.

-- booking_duty_update becomes structured: `type` discriminates one-tap activity kinds from the
-- original free-text NOTE (the column default/back-fill); `payload` carries a short structured
-- value (e.g. "Full meal", "Half", a mood, a medicine name); `importance` drives parent push
-- priority / quiet-hours bypass; `client_update_id` is the nanny app's own-generated idempotency
-- key for its offline retry queue; `media_id` links an optional photo/voice attachment.
ALTER TABLE booking_duty_update ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'NOTE';
ALTER TABLE booking_duty_update ADD COLUMN payload VARCHAR(1000);
ALTER TABLE booking_duty_update ADD COLUMN importance VARCHAR(10) NOT NULL DEFAULT 'NORMAL';
ALTER TABLE booking_duty_update ADD COLUMN client_update_id UUID;
ALTER TABLE booking_duty_update ADD COLUMN media_id BIGINT;
ALTER TABLE booking_duty_update ALTER COLUMN note DROP NOT NULL;
COMMENT ON COLUMN booking_duty_update.type IS 'MEAL, DRINK, NAP_START, NAP_END, DIAPER, PLAY, MEDICINE, MOOD, PHOTO, VOICE_NOTE, INSTRUCTION_DONE, NOTE (free text, the original/default kind)';
COMMENT ON COLUMN booking_duty_update.importance IS 'NORMAL, IMPORTANT, CRITICAL - drives parent push priority and whether quiet hours are bypassed';

-- Media: nanny-captured photo/voice attachments. Every other *_s3_key column in this schema is a
-- bare column on its owning entity; this is the first one needing sha256 dedup and a shared id
-- other tables point back at, so it gets its own table. GCS-backed like everything else here
-- (GcsPhotoUrlService) - uploaded via multipart straight to the backend, never a presigned PUT.
CREATE TABLE media (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    booking_id BIGINT NOT NULL REFERENCES booking(id),
    kind VARCHAR(10) NOT NULL,
    gcs_key VARCHAR(300) NOT NULL,
    sha256 CHAR(64) NOT NULL,
    uploaded_by BIGINT NOT NULL REFERENCES users(id),
    saved_by_parent BOOLEAN NOT NULL DEFAULT false,
    delete_after TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX idx_media_uploader_sha256 ON media (uploaded_by, sha256);
CREATE INDEX idx_media_booking ON media (booking_id);
COMMENT ON COLUMN media.kind IS 'PHOTO or VOICE';

ALTER TABLE booking_duty_update ADD CONSTRAINT fk_booking_duty_update_media FOREIGN KEY (media_id) REFERENCES media(id);
CREATE INDEX idx_booking_duty_update_booking_created ON booking_duty_update (booking_id, created_at DESC);
CREATE UNIQUE INDEX idx_booking_duty_update_client_id ON booking_duty_update (booking_id, client_update_id) WHERE client_update_id IS NOT NULL;

-- Shift instructions: a small per-booking checklist (Main screen's "3 instructions"). The nanny
-- ticking one off also writes an INSTRUCTION_DONE booking_duty_update row for timeline visibility
-- - done_at here is just this checklist's own state, not a duplicate of the timeline entry.
CREATE TABLE shift_instruction (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    booking_id BIGINT NOT NULL REFERENCES booking(id),
    text VARCHAR(300) NOT NULL,
    sort_order SMALLINT NOT NULL DEFAULT 0,
    done_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_shift_instruction_booking ON shift_instruction (booking_id);

-- Medicine schedule: a recurring daily dose tied to a child, scoped to one booking (a new stay
-- gets its own schedule rather than silently inheriting a prior one). Whether a dose was "given"
-- is derived by matching MEDICINE-type booking_duty_update rows against this schedule's time
-- window for the day, not stored here - avoids a second mutable dose-log table to keep in sync.
CREATE TABLE medicine_schedule (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    booking_id BIGINT NOT NULL REFERENCES booking(id),
    child_id BIGINT NOT NULL REFERENCES children(id),
    name VARCHAR(200) NOT NULL,
    dose VARCHAR(100),
    scheduled_time TIME NOT NULL,
    active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_medicine_schedule_booking ON medicine_schedule (booking_id) WHERE active;

-- Parent notification preferences for child-activity updates specifically. Mode/digest/quiet-hours
-- has no home in the existing per-category channel-toggle table (UserNotificationPreference,
-- migration 027) - deliberately a new table scoped to this feature rather than overloading that
-- one's shape.
CREATE TABLE parent_notification_pref (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    parent_id BIGINT NOT NULL UNIQUE REFERENCES parent(id),
    mode VARCHAR(20) NOT NULL DEFAULT 'EVERY',
    digest_every_min INT NOT NULL DEFAULT 120,
    quiet_from TIME,
    quiet_to TIME,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
COMMENT ON COLUMN parent_notification_pref.mode IS 'EVERY, DIGEST, IMPORTANT_ONLY';

-- Parent consent toggles for what the nanny may capture/share about their child. Distinct from
-- nanny_consent (nanny-side: LOCATION, DOCUMENT_UPLOAD) - this is the parent side, gating photo/
-- voice/medicine-log sharing specifically, so it is its own table rather than a generalized
-- polymorphic owner on nanny_consent.
CREATE TABLE parent_consent (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    parent_id BIGINT NOT NULL REFERENCES parent(id),
    purpose VARCHAR(20) NOT NULL,
    granted BOOLEAN NOT NULL DEFAULT true,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX idx_parent_consent_parent_purpose ON parent_consent (parent_id, purpose);
COMMENT ON COLUMN parent_consent.purpose IS 'PHOTOS, VOICE_NOTES, MEDICINE_LOGS';

-- Activity alerts: only the escalation types this feature genuinely adds (PARENT_WORRIED from the
-- parent timeline's "I'm worried" button, MEDICINE_MISSED, SILENCE, LONG_SLEEP). SOS and missed
-- check-in already have real, separate flows (com.ektrepha.workforce, AttendanceAlertJob) and are
-- not reinstated here. The partial unique index keeps at most one OPEN alert per booking+type at
-- a time - a resolved/acked one doesn't block a fresh occurrence later. A full multi-step
-- escalation ladder (timed re-notify, SMS fan-out to an on-call rotation) is deliberately deferred:
-- no SMS provider contract is confirmed for this feature yet, so this release is push-only,
-- single-shot per alert, surfaced to the Care Manager board via the existing outbox/cm_tasks
-- pipeline rather than new ack/resolve endpoints of its own.
CREATE TABLE activity_alert (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    booking_id BIGINT NOT NULL REFERENCES booking(id),
    type VARCHAR(20) NOT NULL,
    status VARCHAR(10) NOT NULL DEFAULT 'OPEN',
    note VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    acked_at TIMESTAMPTZ,
    acked_by BIGINT REFERENCES users(id),
    resolved_at TIMESTAMPTZ
);
CREATE INDEX idx_activity_alert_booking ON activity_alert (booking_id);
CREATE UNIQUE INDEX idx_activity_alert_open_unique ON activity_alert (booking_id, type) WHERE status = 'OPEN';
COMMENT ON COLUMN activity_alert.type IS 'PARENT_WORRIED, MEDICINE_MISSED, SILENCE, LONG_SLEEP';

-- End-of-day rating + share action (ParentReport screen's 5-star rating). The report body itself
-- (sleep/meals/diapers/medicine/best-moments/notes) is computed on the fly by aggregating
-- booking_duty_update for the day - no separate daily_reports table, nothing to keep in sync with
-- the source log.
CREATE TABLE daily_report_rating (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    booking_id BIGINT NOT NULL REFERENCES booking(id),
    report_date DATE NOT NULL,
    stars SMALLINT NOT NULL CHECK (stars BETWEEN 1 AND 5),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX idx_daily_report_rating_booking_date ON daily_report_rating (booking_id, report_date);
