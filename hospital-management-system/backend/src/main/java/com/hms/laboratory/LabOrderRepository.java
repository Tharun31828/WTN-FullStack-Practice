package com.hms.laboratory;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LabOrderRepository extends JpaRepository<LabOrder, String> {
    List<LabOrder> findAllByOrderByRequestedAtDesc();
    List<LabOrder> findByPatientIdOrderByRequestedAtDesc(String patientId);
    List<LabOrder> findByStatusOrderByRequestedAtDesc(String status);
    long countByStatusIn(List<String> statuses);
}
