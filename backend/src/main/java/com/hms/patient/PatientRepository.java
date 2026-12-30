package com.hms.patient;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface PatientRepository extends JpaRepository<Patient, String> {
    Optional<Patient> findByMrn(String mrn);
    Optional<Patient> findByUserId(String userId);
    Optional<Patient> findByEmailIgnoreCase(String email);
    boolean existsByMrn(String mrn);
    long countByCreatedAtBetween(Instant start, Instant end);

    @Query("""
            SELECT p FROM Patient p
            WHERE (:search IS NULL OR :search = ''
                   OR LOWER(p.firstName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(p.lastName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(p.mrn) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(COALESCE(p.email, '')) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(COALESCE(p.phone, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY p.createdAt DESC
            """)
    Page<Patient> search(@Param("search") String search, Pageable pageable);
}
