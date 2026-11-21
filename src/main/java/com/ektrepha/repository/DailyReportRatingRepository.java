package com.ektrepha.repository;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ektrepha.model.DailyReportRating;

public interface DailyReportRatingRepository extends JpaRepository<DailyReportRating, Long> {

	Optional<DailyReportRating> findByBooking_IdAndReportDate(Long bookingId, LocalDate date);

}
