package com.hms.pharmacy;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface InventoryBatchRepository extends JpaRepository<InventoryBatch, String> {
    List<InventoryBatch> findByItemIdOrderByExpiryDateAsc(String itemId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT b FROM InventoryBatch b
            WHERE b.item.id = :itemId
              AND b.quantityOnHand > 0
              AND b.expiryDate >= :today
            ORDER BY b.expiryDate ASC, b.receivedAt ASC
            """)
    List<InventoryBatch> findAvailableForFefoUpdate(@Param("itemId") String itemId, @Param("today") LocalDate today);

    @Query("SELECT b FROM InventoryBatch b WHERE b.quantityOnHand > 0 AND b.expiryDate <= :threshold ORDER BY b.expiryDate ASC")
    List<InventoryBatch> findExpiringOrExpired(@Param("threshold") LocalDate threshold);
}
