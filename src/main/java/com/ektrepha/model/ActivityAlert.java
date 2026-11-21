package com.ektrepha.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * An escalation Live Parent Updates raises on a booking (migration 058) — only the types this
 * feature genuinely adds (PARENT_WORRIED, MEDICINE_MISSED, SILENCE, LONG_SLEEP); SOS and missed
 * check-in already have their own separate flows. The DB's partial unique index keeps at most one
 * OPEN alert per (booking, type) at a time. Surfaced to the Care Manager board via the existing
 * outbox/cm_tasks pipeline (see {@link com.ektrepha.caremanager.event.ActivityAlertRaisedPayload})
 * rather than new ack/resolve endpoints of its own — a full escalation ladder is deliberately
 * deferred (see the migration's own comment).
 */
@Entity
@Table(name = "activity_alert")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ActivityAlert {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "booking_id", nullable = false)
	private Booking booking;

	@Enumerated(EnumType.STRING)
	@Column(name = "type", nullable = false, length = 20)
	private ActivityAlertType type;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 10)
	@Builder.Default
	private ActivityAlertStatus status = ActivityAlertStatus.OPEN;

	@Column(name = "note", length = 500)
	private String note;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "acked_at")
	private Instant ackedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "acked_by")
	private User ackedBy;

	@Column(name = "resolved_at")
	private Instant resolvedAt;

	@PrePersist
	void onCreate() {
		this.createdAt = Instant.now();
	}

}
