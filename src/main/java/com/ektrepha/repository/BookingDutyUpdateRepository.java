package com.ektrepha.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ektrepha.model.BookingDutyUpdate;
import com.ektrepha.model.DutyUpdateType;

public interface BookingDutyUpdateRepository extends JpaRepository<BookingDutyUpdate, Long> {

	/** Parent timeline's cursor pagination - every row after the last one the client already has, oldest-first. */
	List<BookingDutyUpdate> findByBooking_IdAndIdGreaterThanOrderByIdAsc(Long bookingId, Long afterId);

	/** The nanny app's own GET .../updates - today-and-earlier updates for the booking, newest first, so the client can derive "a nap is in progress" from the most recent NAP_START/NAP_END without separate client-only state. */
	List<BookingDutyUpdate> findByBooking_IdOrderByCreatedAtDesc(Long bookingId);

	/** Daily report aggregation - every row for the booking within one calendar day's [start, end) window. */
	List<BookingDutyUpdate> findByBooking_IdAndCreatedAtBetweenOrderByCreatedAtAsc(Long bookingId, Instant from, Instant to);

	/** Idempotent retry detection for the nanny app's offline queue - a duplicate POST with the same clientUpdateId returns the existing row instead of inserting a second one. */
	Optional<BookingDutyUpdate> findByBooking_IdAndClientUpdateId(Long bookingId, UUID clientUpdateId);

	/** SilenceAlertJob - the most recent update of any kind for this booking, to check how long it's been quiet. */
	Optional<BookingDutyUpdate> findTopByBooking_IdOrderByCreatedAtDesc(Long bookingId);

	// LongSleepAlertJob - every NAP_START logged before the cutoff, across every booking. JOIN
	// FETCH is required here (not just a derived query) because the job's sweep method isn't
	// @Transactional (same per-row try/catch reasoning as AttendanceAlertJob's sweeps), so
	// booking/parent/user must already be loaded before the session closes.
	@Query("""
			SELECT u FROM BookingDutyUpdate u JOIN FETCH u.booking b JOIN FETCH b.parent p JOIN FETCH p.user
			WHERE u.type = :type AND u.createdAt < :cutoff
			""")
	List<BookingDutyUpdate> findByTypeAndCreatedAtBefore(@Param("type") DutyUpdateType type, @Param("cutoff") Instant cutoff);

	/** LongSleepAlertJob - whether a later NAP_END exists for the same booking (the nap already ended). */
	boolean existsByBooking_IdAndTypeAndCreatedAtAfter(Long bookingId, DutyUpdateType type, Instant after);

	/** MedicineMissedAlertJob - whether a MEDICINE update was logged within the scheduled dose's +/-60min window today. */
	boolean existsByBooking_IdAndTypeAndCreatedAtBetween(Long bookingId, DutyUpdateType type, Instant from, Instant to);

}
