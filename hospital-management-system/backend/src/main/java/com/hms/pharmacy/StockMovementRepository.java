package com.hms.pharmacy;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, String> {
    List<StockMovement> findTop200ByOrderByCreatedAtDesc();
    List<StockMovement> findByItemIdOrderByCreatedAtDesc(String itemId);
}
