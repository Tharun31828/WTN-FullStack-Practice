package com.hms.pharmacy;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "stock_movements", indexes = {
        @Index(name = "idx_stock_mov_item", columnList = "inventory_item_id"),
        @Index(name = "idx_stock_mov_date", columnList = "created_at")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StockMovement {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "inventory_item_id", nullable = false)
    private InventoryItem item;

    @Column(name = "batch_number", length = 60)
    private String batchNumber;

    @Column(name = "movement_type", nullable = false, length = 30)
    private String movementType; // STOCK_IN, DISPENSE_OUT, ADJUSTMENT, WRITE_OFF

    @Column(name = "quantity_delta", nullable = false)
    private Integer quantityDelta;

    @Column(name = "reference_id", length = 64)
    private String referenceId;

    @Column(length = 300)
    private String reason;

    @Column(name = "actor_email", length = 150)
    private String actorEmail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
