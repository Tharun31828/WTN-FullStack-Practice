package com.hms.pharmacy;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public class PharmacyDtos {

    public record InventoryItemRequest(
            @NotBlank String sku,
            @NotBlank String name,
            @NotBlank String category, // MEDICINE, EQUIPMENT, CONSUMABLE
            @NotBlank String unit,
            @NotNull Integer reorderLevel,
            @NotNull BigDecimal unitPrice,
            String description
    ) {}

    public record BatchRequest(
            @NotBlank String batchNumber,
            @NotNull LocalDate expiryDate,
            @NotNull @Positive Integer quantity,
            BigDecimal purchaseCost,
            String manufacturer
    ) {}

    public record BatchDto(
            String id,
            String itemId,
            String itemName,
            String batchNumber,
            LocalDate expiryDate,
            Integer quantityOnHand,
            BigDecimal purchaseCost,
            String manufacturer,
            boolean expired,
            boolean expiringSoon
    ) {}

    public record InventoryItemDto(
            String id,
            String sku,
            String name,
            String category,
            String unit,
            Integer reorderLevel,
            BigDecimal unitPrice,
            String description,
            int totalStock,
            int usableStock,
            boolean lowStock,
            boolean hasExpiringBatch,
            LocalDate nearestExpiryDate,
            List<BatchDto> batches
    ) {}

    public record AlertDto(
            String type, // LOW_STOCK, EXPIRING_SOON, EXPIRED
            String severity, // WARNING, CRITICAL
            String itemId,
            String itemName,
            String sku,
            String batchNumber,
            Integer quantity,
            LocalDate expiryDate,
            String message
    ) {}

    public record OrderItemInput(
            @NotBlank String inventoryItemId,
            @NotNull @Positive Integer quantity
    ) {}

    public record CreateOrderRequest(
            @NotBlank String patientId,
            String prescriptionId,
            @NotEmpty @Valid List<OrderItemInput> items
    ) {}

    public record OrderItemDto(
            String id,
            String inventoryItemId,
            String itemName,
            Integer quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal,
            String batchAllocations
    ) {}

    public record PharmacyOrderDto(
            String id,
            String orderNo,
            String prescriptionId,
            String patientId,
            String patientName,
            String patientMrn,
            String invoiceId,
            String status,
            BigDecimal totalAmount,
            String dispensedBy,
            Instant dispensedAt,
            List<OrderItemDto> items,
            Instant createdAt
    ) {}

    public record StockMovementDto(
            String id,
            String itemId,
            String itemName,
            String batchNumber,
            String movementType,
            Integer quantityDelta,
            String referenceId,
            String reason,
            String actorEmail,
            Instant createdAt
    ) {}
}
