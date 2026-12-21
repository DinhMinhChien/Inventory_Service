package com.example.inventory_service.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface StockBatchSummaryProjection {
    String getVariantId();

    BigDecimal getInventoryCost();

    Long getQuantityRemaining();

    Long getUnpricedQuantityRemaining();

    LocalDateTime getLatestReceivedAt();

    LocalDateTime getFirstReceivedAt();
}
