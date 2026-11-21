package com.ektrepha.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * One checklist item on the nanny app's Main screen (migration 058) — ticking it off also writes an
 * {@code INSTRUCTION_DONE} {@link BookingDutyUpdate} row for timeline visibility; {@link #doneAt}
 * here is just this checklist's own state, not a duplicate of that timeline entry.
 */
@Entity
@Table(name = "shift_instruction")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShiftInstruction {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "booking_id", nullable = false)
	private Booking booking;

	@Column(name = "text", nullable = false, length = 300)
	private String text;

	@Column(name = "sort_order", nullable = false)
	@Builder.Default
	private short sortOrder = 0;

	@Column(name = "done_at")
	private Instant doneAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		this.createdAt = Instant.now();
	}

}
