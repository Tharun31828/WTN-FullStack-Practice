package com.hms.patient;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "prescription_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PrescriptionItem {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "prescription_id", nullable = false)
    private Prescription prescription;

    @Column(name = "inventory_item_id", length = 36)
    private String inventoryItemId;

    @Column(name = "medication_name", nullable = false, length = 150)
    private String medicationName;

    @Column(length = 80)
    private String dosage;

    @Column(length = 80)
    private String frequency;

    @Column(name = "duration_days")
    private Integer durationDays;

    @Column(nullable = false)
    @Builder.Default
    private Integer quantity = 1;

    @Column(length = 300)
    private String instructions;
}
