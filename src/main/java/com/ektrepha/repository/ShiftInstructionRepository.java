package com.ektrepha.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ektrepha.model.ShiftInstruction;

public interface ShiftInstructionRepository extends JpaRepository<ShiftInstruction, Long> {

	List<ShiftInstruction> findByBooking_IdOrderBySortOrderAsc(Long bookingId);

	Optional<ShiftInstruction> findByIdAndBooking_Id(Long id, Long bookingId);

}
