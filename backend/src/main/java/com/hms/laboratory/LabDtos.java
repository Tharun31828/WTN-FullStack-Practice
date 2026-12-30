package com.hms.laboratory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;

public class LabDtos {

    public record LabTestRequest(
            @NotBlank String code,
            @NotBlank String name,
            String category,
            String sampleType,
            String referenceRange,
            @NotNull BigDecimal price,
            Integer turnaroundHours
    ) {}

    public record LabTestDto(
            String id,
            String code,
            String name,
            String category,
            String sampleType,
            String referenceRange,
            BigDecimal price,
            Integer turnaroundHours,
            boolean active
    ) {}

    public record CreateLabOrderRequest(
            @NotBlank String patientId,
            @NotBlank String testId,
            String doctorId,
            String medicalRecordId
    ) {}

    public record UpdateLabOrderRequest(
            String status,
            String paymentStatus,
            String resultValue,
            String resultNotes,
            Boolean abnormalFlag
    ) {}

    public record LabOrderDto(
            String id,
            String orderNo,
            String patientId,
            String patientName,
            String patientMrn,
            String doctorId,
            String doctorName,
            String testId,
            String testCode,
            String testName,
            String testCategory,
            String referenceRange,
            String medicalRecordId,
            String invoiceId,
            String status,
            String paymentStatus,
            BigDecimal fee,
            String resultValue,
            String resultNotes,
            boolean abnormalFlag,
            String resultDocumentId,
            String verifiedBy,
            Instant requestedAt,
            Instant verifiedAt
    ) {}

    public static LabTestDto toTestDto(LabTestCatalog t) {
        return new LabTestDto(t.getId(), t.getCode(), t.getName(), t.getCategory(),
                t.getSampleType(), t.getReferenceRange(), t.getPrice(), t.getTurnaroundHours(), t.isActive());
    }

    public static LabOrderDto toOrderDto(LabOrder o) {
        return new LabOrderDto(
                o.getId(), o.getOrderNo(), o.getPatient().getId(),
                o.getPatient().getFullName(), o.getPatient().getMrn(),
                o.getDoctor() != null ? o.getDoctor().getId() : null,
                o.getDoctor() != null ? o.getDoctor().getUser().getFullName() : null,
                o.getTest().getId(), o.getTest().getCode(), o.getTest().getName(),
                o.getTest().getCategory(), o.getTest().getReferenceRange(),
                o.getMedicalRecordId(), o.getInvoiceId(), o.getStatus(),
                o.getPaymentStatus(), o.getFee(), o.getResultValue(), o.getResultNotes(),
                o.isAbnormalFlag(), o.getResultDocumentId(), o.getVerifiedBy(),
                o.getRequestedAt(), o.getVerifiedAt()
        );
    }
}
