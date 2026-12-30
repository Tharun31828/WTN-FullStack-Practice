package com.hms.billing;

import com.hms.patient.Patient;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "invoices", indexes = {
        @Index(name = "idx_inv_patient", columnList = "patient_id"),
        @Index(name = "idx_inv_status", columnList = "status"),
        @Index(name = "idx_inv_date", columnList = "issue_date")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Invoice {
    public static final String STATUS_UNPAID = "UNPAID";
    public static final String STATUS_PARTIAL = "PARTIAL";
    public static final String STATUS_PAID = "PAID";
    public static final String STATUS_CANCELLED = "CANCELLED";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @Column(name = "invoice_no", nullable = false, unique = true, length = 40)
    private String invoiceNo;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @Column(name = "appointment_id", length = 36)
    private String appointmentId;

    @Column(name = "doctor_id", length = 36)
    private String doctorId;

    @Column(name = "department_id", length = 36)
    private String departmentId;

    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "tax_rate_percent", nullable = false, precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal taxRatePercent = new BigDecimal("5.00");

    @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "paid_amount", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal paidAmount = BigDecimal.ZERO;

    @Column(name = "due_amount", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal dueAmount = BigDecimal.ZERO;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String status = STATUS_UNPAID;

    @Column(length = 500)
    private String notes;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Builder.Default
    private List<InvoiceLineItem> items = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public void recalculateTotals() {
        BigDecimal sub = items.stream()
                .map(InvoiceLineItem::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal disc = discountAmount == null ? BigDecimal.ZERO : discountAmount.max(BigDecimal.ZERO);
        BigDecimal taxable = sub.subtract(disc).max(BigDecimal.ZERO);
        BigDecimal rate = taxRatePercent == null ? BigDecimal.ZERO : taxRatePercent;
        BigDecimal tax = taxable.multiply(rate)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal total = taxable.add(tax).setScale(2, RoundingMode.HALF_UP);
        BigDecimal paid = paidAmount == null ? BigDecimal.ZERO : paidAmount.setScale(2, RoundingMode.HALF_UP);
        BigDecimal due = total.subtract(paid).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        this.subtotal = sub;
        this.discountAmount = disc.setScale(2, RoundingMode.HALF_UP);
        this.taxAmount = tax;
        this.totalAmount = total;
        this.paidAmount = paid;
        this.dueAmount = due;

        if (!STATUS_CANCELLED.equals(this.status)) {
            if (due.compareTo(BigDecimal.ZERO) == 0 && total.compareTo(BigDecimal.ZERO) > 0) {
                this.status = STATUS_PAID;
            } else if (paid.compareTo(BigDecimal.ZERO) > 0) {
                this.status = STATUS_PARTIAL;
            } else {
                this.status = STATUS_UNPAID;
            }
        }
    }

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
        if (issueDate == null) issueDate = LocalDate.now();
        if (dueDate == null) dueDate = issueDate.plusDays(15);
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }
}
