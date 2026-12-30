package com.hms.billing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, String> {
    Optional<Invoice> findByInvoiceNo(String invoiceNo);
    List<Invoice> findByPatientIdOrderByIssueDateDescCreatedAtDesc(String patientId);
    Optional<Invoice> findFirstByPatientIdAndStatusInOrderByCreatedAtDesc(String patientId, List<String> statuses);
    Optional<Invoice> findFirstByAppointmentId(String appointmentId);

    @Query("""
            SELECT i FROM Invoice i
            WHERE (:start IS NULL OR i.issueDate >= :start)
              AND (:end IS NULL OR i.issueDate <= :end)
              AND (:patientId IS NULL OR :patientId = '' OR i.patient.id = :patientId)
              AND (:deptId IS NULL OR :deptId = '' OR i.departmentId = :deptId)
              AND (:doctorId IS NULL OR :doctorId = '' OR i.doctorId = :doctorId)
              AND (:status IS NULL OR :status = '' OR i.status = :status)
            ORDER BY i.issueDate DESC, i.createdAt DESC
            """)
    List<Invoice> search(@Param("start") LocalDate start,
                         @Param("end") LocalDate end,
                         @Param("patientId") String patientId,
                         @Param("deptId") String deptId,
                         @Param("doctorId") String doctorId,
                         @Param("status") String status);
}
