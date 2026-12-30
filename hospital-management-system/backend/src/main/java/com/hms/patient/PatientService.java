package com.hms.patient;

import com.hms.common.ApiException;
import com.hms.common.AuditService;
import com.hms.common.FileStorageService;
import com.hms.common.PageResponse;
import com.hms.notification.NotificationEvent;
import com.hms.patient.PatientDtos.*;
import static com.hms.patient.PatientDtos.toDocDto;
import static com.hms.patient.PatientDtos.toPatientDto;
import static com.hms.patient.PatientDtos.toRecordDto;
import static com.hms.patient.PatientDtos.toRxDto;
import com.hms.security.SecurityUtils;
import com.hms.security.UserPrincipal;
import com.hms.user.AuthService;
import com.hms.user.Doctor;
import com.hms.user.DoctorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PatientService {
    private final PatientRepository patientRepository;
    private final MedicalRecordRepository recordRepository;
    private final MedicalDocumentRepository documentRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final DoctorRepository doctorRepository;
    private final FileStorageService fileStorageService;
    private final AuthService authService;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    public PageResponse<PatientDto> listPatients(String search, int page, int size) {
        return PageResponse.from(patientRepository.search(search, PageRequest.of(page, Math.min(size, 100)))
                .map(PatientDtos::toPatientDto));
    }

    public PatientDto getMyProfile() {
        UserPrincipal p = SecurityUtils.currentUser();
        Patient patient = patientRepository.findByUserId(p.getId())
                .orElseThrow(() -> ApiException.notFound("Patient profile not found for current user."));
        return toPatientDto(patient);
    }

    public PatientDto getPatient(String id) {
        Patient patient = findAndAuthorizeRead(id);
        return toPatientDto(patient);
    }

    @Transactional
    public PatientDto createPatient(PatientRequest req) {
        Patient p = Patient.builder()
                .mrn(authService.generateMrn())
                .firstName(req.firstName().trim())
                .lastName(req.lastName().trim())
                .dateOfBirth(req.dateOfBirth())
                .gender(req.gender())
                .bloodGroup(req.bloodGroup())
                .email(req.email())
                .phone(req.phone())
                .address(req.address())
                .allergies(req.allergies())
                .insuranceProvider(req.insuranceProvider())
                .insurancePolicyNo(req.insurancePolicyNo())
                .emergencyContactName(req.emergencyContactName())
                .emergencyContactPhone(req.emergencyContactPhone())
                .emergencyContactRelation(req.emergencyContactRelation())
                .consentGiven(req.consentGiven() == null || req.consentGiven())
                .build();
        Patient saved = patientRepository.save(p);
        auditService.record("CREATE_PATIENT", "PATIENT", saved.getId(), "Registered patient " + saved.getMrn());
        return toPatientDto(saved);
    }

    @Transactional
    public PatientDto updatePatient(String id, PatientRequest req) {
        Patient p = patientRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Patient not found."));
        UserPrincipal actor = SecurityUtils.currentUser();
        boolean isOwner = p.getUser() != null && p.getUser().getId().equals(actor.getId());
        if (!isOwner && !SecurityUtils.hasAnyRole("ADMIN", "RECEPTIONIST", "DOCTOR", "NURSE")) {
            throw ApiException.forbidden("You cannot update this patient record.");
        }
        p.setFirstName(req.firstName().trim());
        p.setLastName(req.lastName().trim());
        p.setDateOfBirth(req.dateOfBirth());
        p.setGender(req.gender());
        p.setBloodGroup(req.bloodGroup());
        p.setEmail(req.email());
        p.setPhone(req.phone());
        p.setAddress(req.address());
        p.setAllergies(req.allergies());
        p.setInsuranceProvider(req.insuranceProvider());
        p.setInsurancePolicyNo(req.insurancePolicyNo());
        p.setEmergencyContactName(req.emergencyContactName());
        p.setEmergencyContactPhone(req.emergencyContactPhone());
        p.setEmergencyContactRelation(req.emergencyContactRelation());
        if (req.consentGiven() != null) p.setConsentGiven(req.consentGiven());
        Patient saved = patientRepository.save(p);
        auditService.record("UPDATE_PATIENT", "PATIENT", saved.getId(), "Updated patient " + saved.getMrn());
        return toPatientDto(saved);
    }

    public List<MedicalRecordDto> listRecords(String patientId) {
        findAndAuthorizeRead(patientId);
        return recordRepository.findByPatientIdOrderByVisitDateDescCreatedAtDesc(patientId)
                .stream().map(PatientDtos::toRecordDto).toList();
    }

    @Transactional
    public MedicalRecordDto createRecord(String patientId, MedicalRecordRequest req) {
        Patient patient = patientRepository.findById(patientId)
                .orElseThrow(() -> ApiException.notFound("Patient not found."));
        Doctor doctor = resolveCurrentOrDefaultDoctor();
        MedicalRecord rec = recordRepository.save(MedicalRecord.builder()
                .patient(patient)
                .doctor(doctor)
                .appointmentId(req.appointmentId())
                .visitDate(req.visitDate() != null ? req.visitDate() : LocalDate.now())
                .chiefComplaint(req.chiefComplaint())
                .diagnosis(req.diagnosis().trim())
                .treatmentPlan(req.treatmentPlan())
                .notes(req.notes())
                .bloodPressure(req.bloodPressure())
                .heartRate(req.heartRate())
                .temperature(req.temperature())
                .outcome(StringUtils.hasText(req.outcome()) ? req.outcome() : "FOLLOW_UP")
                .build());
        auditService.record("CREATE_EHR", "MEDICAL_RECORD", rec.getId(),
                "Added EHR entry for " + patient.getMrn() + " by " + doctor.getUser().getFullName());

        notifyPatient(patient, "HEALTH", "New Medical Record Added",
                doctor.getUser().getFullName() + " added a consultation record (" + rec.getDiagnosis() + ") to your chart.");
        return toRecordDto(rec);
    }

    @Transactional
    public MedicalRecordDto updateRecord(String recordId, MedicalRecordRequest req) {
        MedicalRecord rec = recordRepository.findById(recordId)
                .orElseThrow(() -> ApiException.notFound("Medical record not found."));
        if (req.visitDate() != null) rec.setVisitDate(req.visitDate());
        rec.setChiefComplaint(req.chiefComplaint());
        rec.setDiagnosis(req.diagnosis().trim());
        rec.setTreatmentPlan(req.treatmentPlan());
        rec.setNotes(req.notes());
        rec.setBloodPressure(req.bloodPressure());
        rec.setHeartRate(req.heartRate());
        rec.setTemperature(req.temperature());
        if (StringUtils.hasText(req.outcome())) rec.setOutcome(req.outcome());
        MedicalRecord saved = recordRepository.save(rec);
        auditService.record("UPDATE_EHR", "MEDICAL_RECORD", saved.getId(), "Updated EHR version " + saved.getVersion());
        return toRecordDto(saved);
    }

    public List<DocumentDto> listDocuments(String patientId) {
        findAndAuthorizeRead(patientId);
        return documentRepository.findByPatientIdOrderByUploadedAtDesc(patientId)
                .stream().map(PatientDtos::toDocDto).toList();
    }

    @Transactional
    public DocumentDto uploadDocument(String patientId, MultipartFile file, String category, String title, String medicalRecordId) {
        Patient patient = findAndAuthorizeRead(patientId);
        UserPrincipal actor = SecurityUtils.currentUser();
        FileStorageService.StoredFile stored = fileStorageService.store(file, "patients/" + patient.getId());
        MedicalDocument doc = documentRepository.save(MedicalDocument.builder()
                .patient(patient)
                .medicalRecordId(medicalRecordId)
                .category(StringUtils.hasText(category) ? category.toUpperCase() : "TEST_REPORT")
                .title(StringUtils.hasText(title) ? title.trim() : stored.originalFilename())
                .originalFilename(stored.originalFilename())
                .storageKey(stored.storageKey())
                .contentType(stored.contentType())
                .sizeBytes(stored.sizeBytes())
                .uploadedByUserId(actor.getId())
                .uploadedByName(actor.getFullName())
                .build());
        auditService.record("UPLOAD_DOCUMENT", "DOCUMENT", doc.getId(), "Uploaded " + doc.getOriginalFilename() + " for " + patient.getMrn());
        return toDocDto(doc);
    }

    public DocumentDownload getDocumentForDownload(String documentId) {
        MedicalDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> ApiException.notFound("Document not found."));
        findAndAuthorizeRead(doc.getPatient().getId());
        Resource resource = fileStorageService.loadAsResource(doc.getStorageKey());
        return new DocumentDownload(doc, resource);
    }

    @Transactional
    public void deleteDocument(String documentId) {
        MedicalDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> ApiException.notFound("Document not found."));
        fileStorageService.deleteQuietly(doc.getStorageKey());
        documentRepository.delete(doc);
        auditService.record("DELETE_DOCUMENT", "DOCUMENT", documentId, "Deleted document " + doc.getOriginalFilename());
    }

    public List<PrescriptionDto> listPrescriptions(String patientId) {
        if (StringUtils.hasText(patientId)) {
            findAndAuthorizeRead(patientId);
            return prescriptionRepository.findByPatientIdOrderByCreatedAtDesc(patientId)
                    .stream().map(PatientDtos::toRxDto).toList();
        }
        if (!SecurityUtils.hasAnyRole("ADMIN", "DOCTOR", "NURSE", "PHARMACIST")) {
            UserPrincipal p = SecurityUtils.currentUser();
            Patient own = patientRepository.findByUserId(p.getId())
                    .orElseThrow(() -> ApiException.forbidden("Access denied."));
            return prescriptionRepository.findByPatientIdOrderByCreatedAtDesc(own.getId())
                    .stream().map(PatientDtos::toRxDto).toList();
        }
        return prescriptionRepository.findAllByOrderByCreatedAtDesc()
                .stream().map(PatientDtos::toRxDto).toList();
    }

    @Transactional
    public PrescriptionDto createPrescription(String patientId, PrescriptionRequest req) {
        Patient patient = patientRepository.findById(patientId)
                .orElseThrow(() -> ApiException.notFound("Patient not found."));
        Doctor doctor = resolveCurrentOrDefaultDoctor();
        Prescription rx = Prescription.builder()
                .patient(patient)
                .doctor(doctor)
                .medicalRecordId(req.medicalRecordId())
                .notes(req.notes())
                .status("ACTIVE")
                .build();
        for (PrescriptionItemRequest item : req.items()) {
            rx.getItems().add(PrescriptionItem.builder()
                    .prescription(rx)
                    .inventoryItemId(item.inventoryItemId())
                    .medicationName(item.medicationName().trim())
                    .dosage(item.dosage())
                    .frequency(item.frequency())
                    .durationDays(item.durationDays())
                    .quantity(item.quantity())
                    .instructions(item.instructions())
                    .build());
        }
        Prescription saved = prescriptionRepository.save(rx);
        auditService.record("CREATE_RX", "PRESCRIPTION", saved.getId(), "Created prescription for " + patient.getMrn());
        notifyPatient(patient, "HEALTH", "New Prescription Issued",
                doctor.getUser().getFullName() + " issued a new prescription with " + saved.getItems().size() + " medication(s).");
        return toRxDto(saved);
    }

    public Patient findAndAuthorizeRead(String patientId) {
        Patient p = patientRepository.findById(patientId)
                .orElseThrow(() -> ApiException.notFound("Patient not found."));
        if (SecurityUtils.hasAnyRole("ADMIN", "DOCTOR", "NURSE", "RECEPTIONIST", "PHARMACIST", "LAB_TECH")) {
            return p;
        }
        UserPrincipal actor = SecurityUtils.currentUser();
        if (p.getUser() != null && p.getUser().getId().equals(actor.getId())) {
            return p;
        }
        throw ApiException.forbidden("You can only access your own patient records.");
    }

    private Doctor resolveCurrentOrDefaultDoctor() {
        UserPrincipal actor = SecurityUtils.currentUser();
        return doctorRepository.findByUserId(actor.getId())
                .or(() -> doctorRepository.findAllActive().stream().findFirst())
                .orElseThrow(() -> ApiException.badRequest("No doctor profile found."));
    }

    private void notifyPatient(Patient p, String category, String title, String msg) {
        eventPublisher.publishEvent(new NotificationEvent(
                p.getUser() != null ? p.getUser().getId() : null,
                p.getEmail(),
                p.getPhone(),
                category,
                title,
                msg
        ));
    }

    public record DocumentDownload(MedicalDocument document, Resource resource) {}
}
