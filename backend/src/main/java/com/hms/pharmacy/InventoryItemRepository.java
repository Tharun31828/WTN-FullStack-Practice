package com.hms.pharmacy;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, String> {
    Optional<InventoryItem> findBySkuIgnoreCase(String sku);
    Optional<InventoryItem> findFirstByNameIgnoreCase(String name);
    List<InventoryItem> findAllByOrderByNameAsc();
}
