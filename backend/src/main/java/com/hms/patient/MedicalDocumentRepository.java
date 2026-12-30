package com.hms.patient;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MedicalDocumentRepository extends JpaRepository<MedicalDocument, String> {
    List<MedicalDocument> findByPatientIdOrderByUploadedAtDesc(String patientId);
    List<MedicalDocument> findByMedicalRecordIdOrderByUploadedAtDesc(String medicalRecordId);
}
