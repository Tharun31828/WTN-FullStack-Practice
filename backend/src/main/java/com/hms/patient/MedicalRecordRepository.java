package com.hms.patient;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface MedicalRecordRepository extends JpaRepository<MedicalRecord, String> {
    List<MedicalRecord> findByPatientIdOrderByVisitDateDescCreatedAtDesc(String patientId);
    List<MedicalRecord> findByDoctorIdOrderByVisitDateDesc(String doctorId);

    @Query("""
            SELECT m FROM MedicalRecord m
            WHERE m.visitDate BETWEEN :start AND :end
              AND (:deptId IS NULL OR :deptId = '' OR m.doctor.department.id = :deptId)
              AND (:doctorId IS NULL OR :doctorId = '' OR m.doctor.id = :doctorId)
            """)
    List<MedicalRecord> findForAnalytics(@Param("start") LocalDate start,
                                         @Param("end") LocalDate end,
                                         @Param("deptId") String deptId,
                                         @Param("doctorId") String doctorId);
}
