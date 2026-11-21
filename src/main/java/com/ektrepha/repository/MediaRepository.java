package com.ektrepha.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ektrepha.model.Media;

public interface MediaRepository extends JpaRepository<Media, Long> {

	/** Upload dedup - the same uploader re-sending the same bytes (e.g. an offline retry) resolves to the existing row rather than re-uploading to GCS. */
	Optional<Media> findByUploadedByIdAndSha256(Long uploadedBy, String sha256);

	Optional<Media> findByIdAndBooking_Id(Long id, Long bookingId);

}
