package com.example.inventory_service.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record InventoryItemResponse(
        String productId,
        String variantId,
        int quantityOnHand,
        int quantityReserved,
        int available,
        int minimumStock,
        boolean lowStock,
        BigDecimal inventoryCost,
        BigDecimal averageUnitCost,
        BigDecimal latestUnitCost,
        LocalDateTime latestReceivedAt,
        LocalDateTime lastSoldAt,
        LocalDateTime firstReceivedAt
) {
}
