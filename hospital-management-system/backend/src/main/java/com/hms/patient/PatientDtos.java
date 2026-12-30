package com.hms.patient;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public class PatientDtos {

    public record PatientRequest(
            @NotBlank String firstName,
            @NotBlank String lastName,
            LocalDate dateOfBirth,
            String gender,
            String bloodGroup,
            String email,
            String phone,
            String address,
            String allergies,
            String insuranceProvider,
            String insurancePolicyNo,
            String emergencyContactName,
            String emergencyContactPhone,
            String emergencyContactRelation,
            Boolean consentGiven
    ) {}

    public record PatientDto(
            String id,
            String mrn,
            String userId,
            String firstName,
            String lastName,
            String fullName,
            LocalDate dateOfBirth,
            String gender,
            String bloodGroup,
            String email,
            String phone,
            String address,
            String allergies,
            String insuranceProvider,
            String insurancePolicyNo,
            String emergencyContactName,
            String emergencyContactPhone,
            String emergencyContactRelation,
            boolean consentGiven,
            Instant createdAt
    ) {}

    public record MedicalRecordRequest(
            String appointmentId,
            LocalDate visitDate,
            String chiefComplaint,
            @NotBlank String diagnosis,
            String treatmentPlan,
            String notes,
            String bloodPressure,
            String heartRate,
            String temperature,
            String outcome
    ) {}

    public record MedicalRecordDto(
            String id,
            String patientId,
            String patientName,
            String patientMrn,
            String doctorId,
            String doctorName,
            String departmentName,
            String appointmentId,
            LocalDate visitDate,
            String chiefComplaint,
            String diagnosis,
            String treatmentPlan,
            String notes,
            String bloodPressure,
            String heartRate,
            String temperature,
            String outcome,
            Integer version,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record DocumentDto(
            String id,
            String patientId,
            String medicalRecordId,
            String labOrderId,
            String category,
            String title,
            String originalFilename,
            String contentType,
            long sizeBytes,
            String uploadedByName,
            Instant uploadedAt
    ) {}

    public record PrescriptionItemRequest(
            String inventoryItemId,
            @NotBlank String medicationName,
            String dosage,
            String frequency,
            Integer durationDays,
            @Positive Integer quantity,
            String instructions
    ) {}

    public record PrescriptionRequest(
            String medicalRecordId,
            String notes,
            @NotEmpty @Valid List<PrescriptionItemRequest> items
    ) {}

    public record PrescriptionItemDto(
            String id,
            String inventoryItemId,
            String medicationName,
            String dosage,
            String frequency,
            Integer durationDays,
            Integer quantity,
            String instructions
    ) {}

    public record PrescriptionDto(
            String id,
            String patientId,
            String patientName,
            String patientMrn,
            String doctorId,
            String doctorName,
            String medicalRecordId,
            String notes,
            String status,
            List<PrescriptionItemDto> items,
            Instant createdAt
    ) {}

    public static PatientDto toPatientDto(Patient p) {
        return new PatientDto(
                p.getId(), p.getMrn(), p.getUser() != null ? p.getUser().getId() : null,
                p.getFirstName(), p.getLastName(), p.getFullName(),
                p.getDateOfBirth(), p.getGender(), p.getBloodGroup(),
                p.getEmail(), p.getPhone(), p.getAddress(), p.getAllergies(),
                p.getInsuranceProvider(), p.getInsurancePolicyNo(),
                p.getEmergencyContactName(), p.getEmergencyContactPhone(),
                p.getEmergencyContactRelation(), p.isConsentGiven(), p.getCreatedAt()
        );
    }

    public static MedicalRecordDto toRecordDto(MedicalRecord r) {
        return new MedicalRecordDto(
                r.getId(), r.getPatient().getId(), r.getPatient().getFullName(), r.getPatient().getMrn(),
                r.getDoctor().getId(), r.getDoctor().getUser().getFullName(),
                r.getDoctor().getDepartment() != null ? r.getDoctor().getDepartment().getName() : null,
                r.getAppointmentId(), r.getVisitDate(), r.getChiefComplaint(), r.getDiagnosis(),
                r.getTreatmentPlan(), r.getNotes(), r.getBloodPressure(), r.getHeartRate(),
                r.getTemperature(), r.getOutcome(), r.getVersion(), r.getCreatedAt(), r.getUpdatedAt()
        );
    }

    public static DocumentDto toDocDto(MedicalDocument d) {
        return new DocumentDto(
                d.getId(), d.getPatient().getId(), d.getMedicalRecordId(), d.getLabOrderId(),
                d.getCategory(), d.getTitle(), d.getOriginalFilename(), d.getContentType(),
                d.getSizeBytes(), d.getUploadedByName(), d.getUploadedAt()
        );
    }

    public static PrescriptionDto toRxDto(Prescription rx) {
        List<PrescriptionItemDto> items = rx.getItems().stream()
                .map(i -> new PrescriptionItemDto(i.getId(), i.getInventoryItemId(), i.getMedicationName(),
                        i.getDosage(), i.getFrequency(), i.getDurationDays(), i.getQuantity(), i.getInstructions()))
                .toList();
        return new PrescriptionDto(
                rx.getId(), rx.getPatient().getId(), rx.getPatient().getFullName(), rx.getPatient().getMrn(),
                rx.getDoctor().getId(), rx.getDoctor().getUser().getFullName(),
                rx.getMedicalRecordId(), rx.getNotes(), rx.getStatus(), items, rx.getCreatedAt()
        );
    }
}
