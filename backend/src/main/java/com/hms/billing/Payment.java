package com.hms.billing;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payments", indexes = {
        @Index(name = "idx_pay_invoice", columnList = "invoice_id"),
        @Index(name = "idx_pay_ref", columnList = "gateway_ref")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 30)
    private String method; // GATEWAY, CASH, CARD, UPI, INSURANCE

    @Column(name = "gateway_provider", length = 30)
    private String gatewayProvider; // SIMULATED, RAZORPAY, STRIPE

    @Column(name = "gateway_order_id", length = 100)
    private String gatewayOrderId;

    @Column(name = "gateway_ref", unique = true, length = 120)
    private String gatewayRef;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String status = "SUCCESS"; // INITIATED, SUCCESS, FAILED, REFUNDED

    @Column(length = 300)
    private String notes;

    @Column(name = "paid_at", nullable = false)
    private Instant paidAt;

    @PrePersist
    void prePersist() {
        if (paidAt == null) paidAt = Instant.now();
    }
}
