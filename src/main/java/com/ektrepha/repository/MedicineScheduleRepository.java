package com.ektrepha.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.ektrepha.model.MedicineSchedule;

public interface MedicineScheduleRepository extends JpaRepository<MedicineSchedule, Long> {

	List<MedicineSchedule> findByBooking_IdAndActiveTrue(Long bookingId);

	// MedicineMissedAlertJob sweep - every active schedule across every booking, checked against
	// today's duty-update log. JOIN FETCH is required here (not just a derived query) because the
	// job's sweep method isn't @Transactional (same per-row try/catch reasoning as
	// AttendanceAlertJob's sweeps), so booking/nanny/parent/user must already be loaded before the
	// session closes.
	@Query("""
			SELECT ms FROM MedicineSchedule ms JOIN FETCH ms.booking b JOIN FETCH b.nanny n JOIN FETCH n.user JOIN FETCH b.parent p JOIN FETCH p.user
			WHERE ms.active = true
			""")
	List<MedicineSchedule> findByActiveTrue();

}
