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
 * A nanny-captured photo/voice attachment (migration 058) — GCS-backed like every other upload in
 * this schema (see {@link com.ektrepha.storage.GcsPhotoUrlService}), uploaded via multipart straight
 * to the backend rather than a presigned PUT. {@link #sha256} + the unique (uploadedBy, sha256)
 * index let a re-upload of the same bytes (e.g. the nanny app's offline retry queue) dedup to the
 * existing row instead of creating a duplicate GCS object.
 */
@Entity
@Table(name = "media")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Media {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "booking_id", nullable = false)
	private Booking booking;

	@Enumerated(EnumType.STRING)
	@Column(name = "kind", nullable = false, length = 10)
	private MediaKind kind;

	@Column(name = "gcs_key", nullable = false, length = 300)
	private String gcsKey;

	@Column(name = "sha256", nullable = false, length = 64)
	private String sha256;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "uploaded_by", nullable = false)
	private User uploadedBy;

	@Column(name = "saved_by_parent", nullable = false)
	@Builder.Default
	private boolean savedByParent = false;

	/** Not set anywhere yet — a future retention sweep would exempt {@link #savedByParent} rows from deletion; that sweep is deliberately not built in this pass. */
	@Column(name = "delete_after")
	private Instant deleteAfter;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		this.createdAt = Instant.now();
	}

}
