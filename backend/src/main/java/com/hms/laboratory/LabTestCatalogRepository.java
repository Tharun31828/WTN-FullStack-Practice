package com.hms.laboratory;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface LabTestCatalogRepository extends JpaRepository<LabTestCatalog, String> {
    Optional<LabTestCatalog> findByCodeIgnoreCase(String code);
    List<LabTestCatalog> findByActiveTrueOrderByNameAsc();
}
