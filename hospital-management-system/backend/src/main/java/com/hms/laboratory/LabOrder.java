package com.hms.laboratory;

import com.hms.patient.Patient;
import com.hms.user.Doctor;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "lab_orders", indexes = {
        @Index(name = "idx_lab_order_patient", columnList = "patient_id"),
        @Index(name = "idx_lab_order_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LabOrder {
    public static final String STATUS_REQUESTED = "REQUESTED";
    public static final String STATUS_SAMPLE_COLLECTED = "SAMPLE_COLLECTED";
    public static final String STATUS_PROCESSING = "PROCESSING";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_VERIFIED = "VERIFIED";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @Column(name = "order_no", nullable = false, unique = true, length = 40)
    private String orderNo;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "doctor_id")
    private Doctor doctor;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "test_id", nullable = false)
    private LabTestCatalog test;

    @Column(name = "medical_record_id", length = 36)
    private String medicalRecordId;

    @Column(name = "invoice_id", length = 36)
    private String invoiceId;

    @Column(nullable = false, length = 30)
    @Builder.Default
    private String status = STATUS_REQUESTED;

    @Column(name = "payment_status", nullable = false, length = 20)
    @Builder.Default
    private String paymentStatus = "UNPAID"; // UNPAID, BILLED, PAID

    @Column(nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal fee = BigDecimal.ZERO;

    @Column(name = "result_value", length = 255)
    private String resultValue;

    @Column(name = "result_notes", columnDefinition = "TEXT")
    private String resultNotes;

    @Column(name = "abnormal_flag", nullable = false)
    @Builder.Default
    private boolean abnormalFlag = false;

    @Column(name = "result_document_id", length = 36)
    private String resultDocumentId;

    @Column(name = "verified_by", length = 150)
    private String verifiedBy;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @PrePersist
    void prePersist() {
        if (requestedAt == null) requestedAt = Instant.now();
    }
}
