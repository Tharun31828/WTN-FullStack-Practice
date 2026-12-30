package com.hms.pharmacy;

import com.hms.pharmacy.PharmacyDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/pharmacy")
@RequiredArgsConstructor
public class PharmacyController {
    private final PharmacyService pharmacyService;

    @GetMapping("/items")
    @PreAuthorize("hasAnyRole('ADMIN','PHARMACIST','DOCTOR','NURSE')")
    public List<InventoryItemDto> listItems() {
        return pharmacyService.listItems();
    }

    @PostMapping("/items")
    @PreAuthorize("hasAnyRole('ADMIN','PHARMACIST')")
    public ResponseEntity<InventoryItemDto> createItem(@Valid @RequestBody InventoryItemRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pharmacyService.createItem(req));
    }

    @PutMapping("/items/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','PHARMACIST')")
    public InventoryItemDto updateItem(@PathVariable String id, @Valid @RequestBody InventoryItemRequest req) {
        return pharmacyService.updateItem(id, req);
    }

    @PostMapping("/items/{id}/batches")
    @PreAuthorize("hasAnyRole('ADMIN','PHARMACIST')")
    public ResponseEntity<BatchDto> addBatch(@PathVariable String id, @Valid @RequestBody BatchRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pharmacyService.addBatch(id, req));
    }

    @GetMapping("/alerts")
    @PreAuthorize("hasAnyRole('ADMIN','PHARMACIST','DOCTOR')")
    public List<AlertDto> alerts() {
        return pharmacyService.getAlerts();
    }

    @GetMapping("/orders")
    @PreAuthorize("hasAnyRole('ADMIN','PHARMACIST','DOCTOR')")
    public List<PharmacyOrderDto> orders() {
        return pharmacyService.listOrders();
    }

    @PostMapping("/orders")
    @PreAuthorize("hasAnyRole('ADMIN','PHARMACIST')")
    public ResponseEntity<PharmacyOrderDto> createOrder(@Valid @RequestBody CreateOrderRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pharmacyService.createAndDispenseOrder(req));
    }

    @PostMapping("/prescriptions/{prescriptionId}/dispense")
    @PreAuthorize("hasAnyRole('ADMIN','PHARMACIST')")
    public ResponseEntity<PharmacyOrderDto> dispensePrescription(@PathVariable String prescriptionId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pharmacyService.createAndDispenseFromPrescription(prescriptionId));
    }

    @GetMapping("/movements")
    @PreAuthorize("hasAnyRole('ADMIN','PHARMACIST')")
    public List<StockMovementDto> movements() {
        return pharmacyService.listMovements();
    }
}
