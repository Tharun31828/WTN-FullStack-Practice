package com.hms.appointment;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.DayOfWeek;
import java.util.List;
import java.util.Optional;

public interface DoctorScheduleRepository extends JpaRepository<DoctorSchedule, String> {
    List<DoctorSchedule> findByDoctorIdOrderByDayOfWeekAsc(String doctorId);
    Optional<DoctorSchedule> findByDoctorIdAndDayOfWeek(String doctorId, DayOfWeek dayOfWeek);
}
