package com.hms.billing;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, String> {
    List<Payment> findByInvoiceIdOrderByPaidAtDesc(String invoiceId);
    List<Payment> findByInvoicePatientIdOrderByPaidAtDesc(String patientId);
    Optional<Payment> findByGatewayRef(String gatewayRef);
    List<Payment> findAllByOrderByPaidAtDesc();
}
