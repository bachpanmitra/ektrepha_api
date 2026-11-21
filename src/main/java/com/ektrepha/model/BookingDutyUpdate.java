package com.ektrepha.model;

import java.time.Instant;
import java.util.UUID;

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
 * A note/one-tap activity the nanny logs during a shift (migration 057, structured by migration
 * 058) - e.g. "started lunch", or a one-tap MEAL/NAP_START/MEDICINE/etc. entry. Append-only: no
 * edit/delete path, matching the app's single addDutyUpdate action.
 */
@Entity
@Table(name = "booking_duty_update")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingDutyUpdate {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "booking_id", nullable = false)
	private Booking booking;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "nanny_id", nullable = false)
	private Nanny nanny;

	/** The original free-text note - still used for {@link DutyUpdateType#NOTE}; nullable since a one-tap activity update carries its value in {@link #payload} instead. */
	@Column(name = "note", nullable = true, length = 1000)
	private String note;

	@Enumerated(EnumType.STRING)
	@Column(name = "type", nullable = false, length = 20)
	@Builder.Default
	private DutyUpdateType type = DutyUpdateType.NOTE;

	/** A short structured value for a one-tap activity (e.g. "Full meal", "Half", a mood, a medicine name). */
	@Column(name = "payload", length = 1000)
	private String payload;

	@Enumerated(EnumType.STRING)
	@Column(name = "importance", nullable = false, length = 10)
	@Builder.Default
	private UpdateImportance importance = UpdateImportance.NORMAL;

	/** The nanny app's own-generated idempotency key for its offline retry queue - unique per booking when set. */
	@Column(name = "client_update_id")
	private UUID clientUpdateId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "media_id")
	private Media media;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		this.createdAt = Instant.now();
	}

}
