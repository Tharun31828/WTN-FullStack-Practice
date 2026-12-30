package com.hms.appointment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public interface AppointmentRepository extends JpaRepository<Appointment, String> {
    List<Appointment> findByDoctorIdAndAppointmentDateOrderByStartTimeAsc(String doctorId, LocalDate date);
    List<Appointment> findByPatientIdOrderByAppointmentDateDescStartTimeDesc(String patientId);
    List<Appointment> findByAppointmentDateAndStatusAndReminderSentFalse(LocalDate date, String status);

    @Query("""
            SELECT a FROM Appointment a
            WHERE a.doctor.id = :doctorId
              AND a.appointmentDate = :date
              AND a.status = 'SCHEDULED'
              AND (:excludeId IS NULL OR a.id <> :excludeId)
              AND a.startTime < :endTime
              AND a.endTime > :startTime
            """)
    List<Appointment> findOverlapping(@Param("doctorId") String doctorId,
                                      @Param("date") LocalDate date,
                                      @Param("startTime") LocalTime startTime,
                                      @Param("endTime") LocalTime endTime,
                                      @Param("excludeId") String excludeId);

    @Query("""
            SELECT a FROM Appointment a
            WHERE (:start IS NULL OR a.appointmentDate >= :start)
              AND (:end IS NULL OR a.appointmentDate <= :end)
              AND (:doctorId IS NULL OR :doctorId = '' OR a.doctor.id = :doctorId)
              AND (:patientId IS NULL OR :patientId = '' OR a.patient.id = :patientId)
              AND (:deptId IS NULL OR :deptId = '' OR a.doctor.department.id = :deptId)
              AND (:status IS NULL OR :status = '' OR a.status = :status)
            ORDER BY a.appointmentDate DESC, a.startTime ASC
            """)
    List<Appointment> search(@Param("start") LocalDate start,
                             @Param("end") LocalDate end,
                             @Param("doctorId") String doctorId,
                             @Param("patientId") String patientId,
                             @Param("deptId") String deptId,
                             @Param("status") String status);

    long countByAppointmentDateBetweenAndStatus(LocalDate start, LocalDate end, String status);
}
