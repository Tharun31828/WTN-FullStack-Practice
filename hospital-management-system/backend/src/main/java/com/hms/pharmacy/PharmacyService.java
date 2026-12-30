package com.hms.pharmacy;

import com.hms.billing.BillingService;
import com.hms.common.ApiException;
import com.hms.common.AuditService;
import com.hms.common.HmsProperties;
import com.hms.notification.NotificationEvent;
import com.hms.patient.Patient;
import com.hms.patient.PatientRepository;
import com.hms.patient.Prescription;
import com.hms.patient.PrescriptionItem;
import com.hms.patient.PrescriptionRepository;
import com.hms.pharmacy.PharmacyDtos.*;
import com.hms.security.SecurityUtils;
import com.hms.security.UserPrincipal;
import com.hms.user.User;
import com.hms.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PharmacyService {
    private final InventoryItemRepository itemRepository;
    private final InventoryBatchRepository batchRepository;
    private final PharmacyOrderRepository orderRepository;
    private final StockMovementRepository movementRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PatientRepository patientRepository;
    private final UserRepository userRepository;
    private final BillingService billingService;
    private final HmsProperties properties;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    public List<InventoryItemDto> listItems() {
        LocalDate today = LocalDate.now();
        LocalDate soon = today.plusDays(properties.pharmacy().expiryWarningDays());
        return itemRepository.findAllByOrderByNameAsc().stream()
                .map(item -> toItemDto(item, today, soon))
                .toList();
    }

    @Transactional
    public InventoryItemDto createItem(InventoryItemRequest req) {
        if (itemRepository.findBySkuIgnoreCase(req.sku().trim()).isPresent()) {
            throw ApiException.conflict("SKU already exists: " + req.sku());
        }
        InventoryItem item = itemRepository.save(InventoryItem.builder()
                .sku(req.sku().trim().toUpperCase())
                .name(req.name().trim())
                .category(req.category().trim().toUpperCase())
                .unit(req.unit().trim().toUpperCase())
                .reorderLevel(req.reorderLevel())
                .unitPrice(req.unitPrice().setScale(2, RoundingMode.HALF_UP))
                .description(req.description())
                .build());
        auditService.record("CREATE_INV_ITEM", "INVENTORY", item.getId(), "Created item " + item.getSku());
        return toItemDto(item, LocalDate.now(), LocalDate.now().plusDays(properties.pharmacy().expiryWarningDays()));
    }

    @Transactional
    public InventoryItemDto updateItem(String itemId, InventoryItemRequest req) {
        InventoryItem item = itemRepository.findById(itemId)
                .orElseThrow(() -> ApiException.notFound("Inventory item not found."));
        item.setName(req.name().trim());
        item.setCategory(req.category().trim().toUpperCase());
        item.setUnit(req.unit().trim().toUpperCase());
        item.setReorderLevel(req.reorderLevel());
        item.setUnitPrice(req.unitPrice().setScale(2, RoundingMode.HALF_UP));
        item.setDescription(req.description());
        itemRepository.save(item);
        return toItemDto(item, LocalDate.now(), LocalDate.now().plusDays(properties.pharmacy().expiryWarningDays()));
    }

    @Transactional
    public BatchDto addBatch(String itemId, BatchRequest req) {
        InventoryItem item = itemRepository.findById(itemId)
                .orElseThrow(() -> ApiException.notFound("Inventory item not found."));
        InventoryBatch batch = batchRepository.save(InventoryBatch.builder()
                .item(item)
                .batchNumber(req.batchNumber().trim().toUpperCase())
                .expiryDate(req.expiryDate())
                .quantityOnHand(req.quantity())
                .purchaseCost(req.purchaseCost())
                .manufacturer(req.manufacturer())
                .build());

        movementRepository.save(StockMovement.builder()
                .item(item)
                .batchNumber(batch.getBatchNumber())
                .movementType("STOCK_IN")
                .quantityDelta(req.quantity())
                .referenceId(batch.getId())
                .reason("Batch stock received (exp " + req.expiryDate() + ")")
                .actorEmail(SecurityUtils.currentUser().getEmail())
                .build());

        auditService.record("STOCK_IN", "INVENTORY", item.getId(),
                "Added " + req.quantity() + " units, batch " + batch.getBatchNumber());
        LocalDate today = LocalDate.now();
        return toBatchDto(batch, today, today.plusDays(properties.pharmacy().expiryWarningDays()));
    }

    public List<AlertDto> getAlerts() {
        LocalDate today = LocalDate.now();
        LocalDate soon = today.plusDays(properties.pharmacy().expiryWarningDays());
        List<AlertDto> alerts = new ArrayList<>();

        for (InventoryItem item : itemRepository.findAllByOrderByNameAsc()) {
            List<InventoryBatch> batches = batchRepository.findByItemIdOrderByExpiryDateAsc(item.getId());
            int usable = batches.stream()
                    .filter(b -> b.getQuantityOnHand() > 0 && !b.getExpiryDate().isBefore(today))
                    .mapToInt(InventoryBatch::getQuantityOnHand).sum();
            if (usable <= item.getReorderLevel()) {
                alerts.add(new AlertDto("LOW_STOCK", usable == 0 ? "CRITICAL" : "WARNING",
                        item.getId(), item.getName(), item.getSku(), null, usable, null,
                        "Usable stock (" + usable + " " + item.getUnit() + ") is at or below reorder level (" + item.getReorderLevel() + ")."));
            }
        }

        for (InventoryBatch b : batchRepository.findExpiringOrExpired(soon)) {
            boolean expired = b.getExpiryDate().isBefore(today);
            alerts.add(new AlertDto(expired ? "EXPIRED" : "EXPIRING_SOON",
                    expired ? "CRITICAL" : "WARNING",
                    b.getItem().getId(), b.getItem().getName(), b.getItem().getSku(),
                    b.getBatchNumber(), b.getQuantityOnHand(), b.getExpiryDate(),
                    expired ? "Batch " + b.getBatchNumber() + " expired on " + b.getExpiryDate() + " (" + b.getQuantityOnHand() + " remaining)."
                            : "Batch " + b.getBatchNumber() + " expires on " + b.getExpiryDate() + " (" + b.getQuantityOnHand() + " remaining)."));
        }
        return alerts;
    }

    public List<PharmacyOrderDto> listOrders() {
        return orderRepository.findAllByOrderByCreatedAtDesc().stream().map(this::toOrderDto).toList();
    }

    public List<StockMovementDto> listMovements() {
        return movementRepository.findTop200ByOrderByCreatedAtDesc().stream()
                .map(m -> new StockMovementDto(m.getId(), m.getItem().getId(), m.getItem().getName(),
                        m.getBatchNumber(), m.getMovementType(), m.getQuantityDelta(),
                        m.getReferenceId(), m.getReason(), m.getActorEmail(), m.getCreatedAt()))
                .toList();
    }

    @Transactional
    public PharmacyOrderDto createAndDispenseFromPrescription(String prescriptionId) {
        Prescription rx = prescriptionRepository.findById(prescriptionId)
                .orElseThrow(() -> ApiException.notFound("Prescription not found."));
        if ("DISPENSED".equals(rx.getStatus())) {
            throw ApiException.conflict("Prescription has already been dispensed.");
        }
        List<OrderItemInput> orderInputs = new ArrayList<>();
        for (PrescriptionItem pi : rx.getItems()) {
            InventoryItem inv = null;
            if (pi.getInventoryItemId() != null) {
                inv = itemRepository.findById(pi.getInventoryItemId()).orElse(null);
            }
            if (inv == null) {
                inv = itemRepository.findFirstByNameIgnoreCase(pi.getMedicationName()).orElse(null);
            }
            if (inv == null) {
                throw ApiException.badRequest("Medication '" + pi.getMedicationName()
                        + "' is not linked to an inventory item. Add it to Pharmacy Inventory first.");
            }
            orderInputs.add(new OrderItemInput(inv.getId(), pi.getQuantity()));
        }
        PharmacyOrderDto dto = createAndDispenseOrder(new CreateOrderRequest(rx.getPatient().getId(), rx.getId(), orderInputs));
        rx.setStatus("DISPENSED");
        prescriptionRepository.save(rx);
        return dto;
    }

    @Transactional
    public PharmacyOrderDto createAndDispenseOrder(CreateOrderRequest req) {
        Patient patient = patientRepository.findById(req.patientId())
                .orElseThrow(() -> ApiException.notFound("Patient not found."));
        UserPrincipal actor = SecurityUtils.currentUser();
        LocalDate today = LocalDate.now();

        PharmacyOrder order = PharmacyOrder.builder()
                .orderNo(generateOrderNo())
                .prescriptionId(req.prescriptionId())
                .patient(patient)
                .status(PharmacyOrder.STATUS_DISPENSED)
                .dispensedBy(actor.getFullName())
                .dispensedAt(Instant.now())
                .build();

        BigDecimal total = BigDecimal.ZERO;
        for (OrderItemInput inp : req.items()) {
            InventoryItem item = itemRepository.findById(inp.inventoryItemId())
                    .orElseThrow(() -> ApiException.notFound("Inventory item not found."));
            // FEFO deduction with pessimistic write lock
            List<InventoryBatch> batches = batchRepository.findAvailableForFefoUpdate(item.getId(), today);
            int remaining = inp.quantity();
            List<String> allocs = new ArrayList<>();
            for (InventoryBatch b : batches) {
                if (remaining <= 0) break;
                int take = Math.min(b.getQuantityOnHand(), remaining);
                b.setQuantityOnHand(b.getQuantityOnHand() - take);
                batchRepository.save(b);
                remaining -= take;
                allocs.add(b.getBatchNumber() + ":" + take);

                movementRepository.save(StockMovement.builder()
                        .item(item)
                        .batchNumber(b.getBatchNumber())
                        .movementType("DISPENSE_OUT")
                        .quantityDelta(-take)
                        .referenceId(order.getOrderNo())
                        .reason("Dispensed to " + patient.getMrn())
                        .actorEmail(actor.getEmail())
                        .build());
            }
            if (remaining > 0) {
                throw ApiException.conflict("Insufficient non-expired stock for " + item.getName()
                        + ". Short by " + remaining + " " + item.getUnit() + ".");
            }

            BigDecimal lineTotal = item.getUnitPrice().multiply(BigDecimal.valueOf(inp.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            total = total.add(lineTotal);

            order.getItems().add(PharmacyOrderItem.builder()
                    .order(order)
                    .inventoryItem(item)
                    .itemName(item.getName())
                    .quantity(inp.quantity())
                    .unitPrice(item.getUnitPrice())
                    .lineTotal(lineTotal)
                    .batchAllocations(String.join(", ", allocs))
                    .build());
        }

        order.setTotalAmount(total);
        PharmacyOrder saved = orderRepository.save(order);

        // Auto-post pharmacy charges to patient's open invoice
        var invoice = billingService.addAutoCharge(
                patient, null, null, null,
                "PRESCRIPTION", saved.getId(),
                "Pharmacy Order " + saved.getOrderNo() + " (" + saved.getItems().size() + " item(s))",
                1, total
        );
        saved.setInvoiceId(invoice.getId());
        orderRepository.save(saved);

        auditService.record("DISPENSE_ORDER", "PHARMACY", saved.getId(),
                "Dispensed " + saved.getOrderNo() + " for " + patient.getMrn() + " total " + total);

        // Check low-stock right after dispensing
        checkLowStockAndNotify(saved);
        return toOrderDto(saved);
    }

    // Daily pharmacy expiry & low-stock alert job at 07:30 AM (no Kafka needed!)
    @Scheduled(cron = "0 30 7 * * *")
    public void scheduledStockAndExpiryScan() {
        List<AlertDto> alerts = getAlerts();
        if (alerts.isEmpty()) return;
        List<User> recipients = userRepository.findActiveByRoleNames(List.of("ADMIN", "PHARMACIST"));
        String summary = alerts.size() + " pharmacy alert(s) require attention ("
                + alerts.stream().filter(a -> "CRITICAL".equals(a.severity())).count() + " critical).";
        for (User u : recipients) {
            eventPublisher.publishEvent(new NotificationEvent(
                    u.getId(), u.getEmail(), u.getPhone(), "PHARMACY",
                    "Daily Pharmacy Stock & Expiry Alert", summary));
        }
    }

    private void checkLowStockAndNotify(PharmacyOrder order) {
        LocalDate today = LocalDate.now();
        for (PharmacyOrderItem oi : order.getItems()) {
            InventoryItem item = oi.getInventoryItem();
            if (item == null) continue;
            int usable = batchRepository.findByItemIdOrderByExpiryDateAsc(item.getId()).stream()
                    .filter(b -> b.getQuantityOnHand() > 0 && !b.getExpiryDate().isBefore(today))
                    .mapToInt(InventoryBatch::getQuantityOnHand).sum();
            if (usable <= item.getReorderLevel()) {
                for (User u : userRepository.findActiveByRoleNames(List.of("ADMIN", "PHARMACIST"))) {
                    eventPublisher.publishEvent(new NotificationEvent(
                            u.getId(), u.getEmail(), null, "PHARMACY",
                            "Low Stock Alert: " + item.getName(),
                            item.getName() + " (" + item.getSku() + ") dropped to " + usable + " " + item.getUnit()
                                    + " (reorder level: " + item.getReorderLevel() + ")."));
                }
            }
        }
    }

    private InventoryItemDto toItemDto(InventoryItem item, LocalDate today, LocalDate soon) {
        List<BatchDto> batches = batchRepository.findByItemIdOrderByExpiryDateAsc(item.getId()).stream()
                .map(b -> toBatchDto(b, today, soon))
                .toList();
        int totalStock = batches.stream().mapToInt(BatchDto::quantityOnHand).sum();
        int usableStock = batches.stream().filter(b -> !b.expired()).mapToInt(BatchDto::quantityOnHand).sum();
        boolean hasExpiring = batches.stream().anyMatch(b -> b.quantityOnHand() > 0 && (b.expired() || b.expiringSoon()));
        LocalDate nearest = batches.stream().filter(b -> b.quantityOnHand() > 0).map(BatchDto::expiryDate).findFirst().orElse(null);
        return new InventoryItemDto(
                item.getId(), item.getSku(), item.getName(), item.getCategory(), item.getUnit(),
                item.getReorderLevel(), item.getUnitPrice(), item.getDescription(),
                totalStock, usableStock, usableStock <= item.getReorderLevel(), hasExpiring, nearest, batches
        );
    }

    private BatchDto toBatchDto(InventoryBatch b, LocalDate today, LocalDate soon) {
        boolean expired = b.getExpiryDate().isBefore(today);
        boolean expiringSoon = !expired && !b.getExpiryDate().isAfter(soon);
        return new BatchDto(b.getId(), b.getItem().getId(), b.getItem().getName(),
                b.getBatchNumber(), b.getExpiryDate(), b.getQuantityOnHand(),
                b.getPurchaseCost(), b.getManufacturer(), expired, expiringSoon);
    }

    private PharmacyOrderDto toOrderDto(PharmacyOrder o) {
        List<OrderItemDto> items = o.getItems().stream()
                .map(i -> new OrderItemDto(i.getId(), i.getInventoryItem() != null ? i.getInventoryItem().getId() : null,
                        i.getItemName(), i.getQuantity(), i.getUnitPrice(), i.getLineTotal(), i.getBatchAllocations()))
                .toList();
        return new PharmacyOrderDto(o.getId(), o.getOrderNo(), o.getPrescriptionId(),
                o.getPatient().getId(), o.getPatient().getFullName(), o.getPatient().getMrn(),
                o.getInvoiceId(), o.getStatus(), o.getTotalAmount(), o.getDispensedBy(),
                o.getDispensedAt(), items, o.getCreatedAt());
    }

    private String generateOrderNo() {
        return String.format("RXO-%s-%04d", Year.now().getValue(), orderRepository.count() + 1);
    }
}
