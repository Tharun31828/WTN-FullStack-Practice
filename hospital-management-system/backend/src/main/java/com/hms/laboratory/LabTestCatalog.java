package com.hms.laboratory;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "lab_test_catalog")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LabTestCatalog {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 80)
    private String category; // HEMATOLOGY, BIOCHEMISTRY, RADIOLOGY, MICROBIOLOGY, etc.

    @Column(name = "sample_type", length = 60)
    private String sampleType;

    @Column(name = "reference_range", length = 200)
    private String referenceRange;

    @Column(nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal price = BigDecimal.ZERO;

    @Column(name = "turnaround_hours")
    @Builder.Default
    private Integer turnaroundHours = 24;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;
}
