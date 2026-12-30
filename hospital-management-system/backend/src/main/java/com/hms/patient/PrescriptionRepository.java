package com.hms.patient;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PrescriptionRepository extends JpaRepository<Prescription, String> {
    List<Prescription> findByPatientIdOrderByCreatedAtDesc(String patientId);
    List<Prescription> findByStatusOrderByCreatedAtDesc(String status);
    List<Prescription> findAllByOrderByCreatedAtDesc();
}
