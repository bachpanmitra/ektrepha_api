package com.ektrepha.model;

import java.time.Instant;
import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One row per parent (migration 058) — how often they want Live Parent Updates pushes. Distinct
 * from the per-category channel-toggle table ({@code UserNotificationPreference}, migration 027);
 * deliberately a new table scoped to this feature rather than overloading that one's shape.
 */
@Entity
@Table(name = "parent_notification_pref")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ParentNotificationPref {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "parent_id", nullable = false, unique = true)
	private Parent parent;

	@Enumerated(EnumType.STRING)
	@Column(name = "mode", nullable = false, length = 20)
	@Builder.Default
	private NotificationMode mode = NotificationMode.EVERY;

	@Column(name = "digest_every_min", nullable = false)
	@Builder.Default
	private int digestEveryMin = 120;

	@Column(name = "quiet_from")
	private LocalTime quietFrom;

	@Column(name = "quiet_to")
	private LocalTime quietTo;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		this.createdAt = now;
		this.updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		this.updatedAt = Instant.now();
	}

}
