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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Parent consent toggles for what the nanny may capture/share about their child (migration 058) —
 * the parent-side counterpart to {@link NannyConsent}. Absence of a row means "granted" (the
 * migration's own {@code DEFAULT true}), so the parent never has to explicitly opt in before any
 * row exists.
 */
@Entity
@Table(name = "parent_consent")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ParentConsent {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "parent_id", nullable = false)
	private Parent parent;

	@Enumerated(EnumType.STRING)
	@Column(name = "purpose", nullable = false, length = 20)
	private ParentConsentPurpose purpose;

	@Column(name = "granted", nullable = false)
	@Builder.Default
	private boolean granted = true;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@PrePersist
	void onCreate() {
		this.updatedAt = Instant.now();
	}

	@PreUpdate
	void onUpdate() {
		this.updatedAt = Instant.now();
	}

}
