package com.example.inventory_service.repository;

import com.example.inventory_service.dto.StockBatchSummaryProjection;
import com.example.inventory_service.entity.StockBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface StockBatchRepository extends JpaRepository<StockBatch, String> {
    @Query("""
        SELECT b.variantId AS variantId,
               COALESCE(SUM(COALESCE(b.unitCost, 0.00) * b.quantityRemaining), 0.00) AS inventoryCost,
               SUM(b.quantityRemaining) AS quantityRemaining,
               SUM(CASE WHEN b.unitCost IS NULL THEN b.quantityRemaining ELSE 0 END) AS unpricedQuantityRemaining,
               MAX(b.receivedAt) AS latestReceivedAt,
               MIN(b.receivedAt) AS firstReceivedAt
        FROM StockBatch b
        WHERE b.variantId IN :variantIds
          AND b.deleted = false
        GROUP BY b.variantId
        """)
    List<StockBatchSummaryProjection> summarizeByVariantIds(@Param("variantIds") Collection<String> variantIds);

    List<StockBatch> findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtDescIdDesc(
            String shopId,
            Collection<String> variantIds);

    List<StockBatch> findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtAscIdAsc(
            String shopId,
            Collection<String> variantIds);

    List<StockBatch> findByShopIdAndProductIdInAndDeletedFalseOrderByReceivedAtDescIdDesc(
            String shopId,
            Collection<String> productIds);

    List<StockBatch> findByShopIdAndProductIdInAndDeletedFalseOrderByReceivedAtAsc(
            String shopId,
            Collection<String> productIds);

    List<StockBatch> findByShopIdAndProductIdInAndDeletedFalseOrderByReceivedAtAscIdAsc(
            String shopId,
            Collection<String> productIds);

    List<StockBatch> findByShopIdAndDeletedFalseOrderByReceivedAtAsc(String shopId);
}
