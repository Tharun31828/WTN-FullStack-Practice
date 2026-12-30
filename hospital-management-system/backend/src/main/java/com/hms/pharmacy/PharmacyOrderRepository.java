package com.hms.pharmacy;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PharmacyOrderRepository extends JpaRepository<PharmacyOrder, String> {
    List<PharmacyOrder> findAllByOrderByCreatedAtDesc();
    List<PharmacyOrder> findByPatientIdOrderByCreatedAtDesc(String patientId);
}
