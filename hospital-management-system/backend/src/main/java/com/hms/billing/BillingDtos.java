package com.hms.billing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public class BillingDtos {

    public record LineItemRequest(
            @NotBlank String itemType,
            String referenceId,
            @NotBlank String description,
            @NotNull @Positive Integer quantity,
            @NotNull BigDecimal unitPrice
    ) {}

    public record CreateInvoiceRequest(
            @NotBlank String patientId,
            String appointmentId,
            String doctorId,
            String departmentId,
            BigDecimal discountAmount,
            BigDecimal taxRatePercent,
            LocalDate dueDate,
            String notes,
            @NotEmpty @Valid List<LineItemRequest> items
    ) {}

    public record InvoiceItemDto(
            String id,
            String itemType,
            String referenceId,
            String description,
            Integer quantity,
            BigDecimal unitPrice,
            BigDecimal amount
    ) {}

    public record InvoiceDto(
            String id,
            String invoiceNo,
            String patientId,
            String patientName,
            String patientMrn,
            String appointmentId,
            String doctorId,
            String departmentId,
            LocalDate issueDate,
            LocalDate dueDate,
            BigDecimal subtotal,
            BigDecimal taxRatePercent,
            BigDecimal taxAmount,
            BigDecimal discountAmount,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal dueAmount,
            String status,
            String notes,
            List<InvoiceItemDto> items,
            Instant createdAt
    ) {}

    public record RecordPaymentRequest(
            @NotNull @Positive BigDecimal amount,
            @NotBlank String method, // CASH, CARD, UPI, INSURANCE, GATEWAY
            String gatewayRef,
            String notes
    ) {}

    public record InitiateGatewayOrderRequest(
            @NotNull @Positive BigDecimal amount
    ) {}

    public record GatewayOrderResponse(
            String invoiceId,
            String invoiceNo,
            String gatewayProvider,
            String gatewayOrderId,
            BigDecimal amount,
            String currency,
            String publicKey,
            String demoSignatureHint
    ) {}

    public record VerifyGatewayPaymentRequest(
            @NotBlank String gatewayOrderId,
            @NotBlank String gatewayPaymentId,
            @NotBlank String signature,
            @NotNull @Positive BigDecimal amount
    ) {}

    public record PaymentDto(
            String id,
            String invoiceId,
            String invoiceNo,
            String patientId,
            String patientName,
            BigDecimal amount,
            String method,
            String gatewayProvider,
            String gatewayOrderId,
            String gatewayRef,
            String status,
            String notes,
            Instant paidAt
    ) {}

    public static InvoiceDto toInvoiceDto(Invoice inv) {
        List<InvoiceItemDto> items = inv.getItems().stream()
                .map(i -> new InvoiceItemDto(i.getId(), i.getItemType(), i.getReferenceId(),
                        i.getDescription(), i.getQuantity(), i.getUnitPrice(), i.getAmount()))
                .toList();
        return new InvoiceDto(
                inv.getId(), inv.getInvoiceNo(), inv.getPatient().getId(),
                inv.getPatient().getFullName(), inv.getPatient().getMrn(),
                inv.getAppointmentId(), inv.getDoctorId(), inv.getDepartmentId(),
                inv.getIssueDate(), inv.getDueDate(), inv.getSubtotal(),
                inv.getTaxRatePercent(), inv.getTaxAmount(), inv.getDiscountAmount(),
                inv.getTotalAmount(), inv.getPaidAmount(), inv.getDueAmount(),
                inv.getStatus(), inv.getNotes(), items, inv.getCreatedAt()
        );
    }

    public static PaymentDto toPaymentDto(Payment p) {
        return new PaymentDto(
                p.getId(), p.getInvoice().getId(), p.getInvoice().getInvoiceNo(),
                p.getInvoice().getPatient().getId(), p.getInvoice().getPatient().getFullName(),
                p.getAmount(), p.getMethod(), p.getGatewayProvider(),
                p.getGatewayOrderId(), p.getGatewayRef(), p.getStatus(), p.getNotes(), p.getPaidAt()
        );
    }
}
