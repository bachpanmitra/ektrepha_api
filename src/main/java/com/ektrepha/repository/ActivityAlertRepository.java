package com.ektrepha.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ektrepha.model.ActivityAlert;
import com.ektrepha.model.ActivityAlertStatus;
import com.ektrepha.model.ActivityAlertType;

public interface ActivityAlertRepository extends JpaRepository<ActivityAlert, Long> {

	/** Dedup check before creating a new OPEN alert of the same type - matches the DB's partial unique index (booking_id, type) WHERE status = 'OPEN'. */
	Optional<ActivityAlert> findByBooking_IdAndTypeAndStatus(Long bookingId, ActivityAlertType type, ActivityAlertStatus status);

	/** Every OPEN alert - not surfaced via any controller in this pass, kept for a future admin view. */
	List<ActivityAlert> findByStatus(ActivityAlertStatus status);

}
