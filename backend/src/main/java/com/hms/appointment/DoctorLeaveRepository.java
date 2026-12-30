package com.hms.appointment;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DoctorLeaveRepository extends JpaRepository<DoctorLeave, String> {
    List<DoctorLeave> findByDoctorIdOrderByLeaveDateAsc(String doctorId);
    Optional<DoctorLeave> findByDoctorIdAndLeaveDate(String doctorId, LocalDate leaveDate);
}
