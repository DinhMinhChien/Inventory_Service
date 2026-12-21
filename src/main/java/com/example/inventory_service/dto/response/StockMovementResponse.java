package com.example.inventory_service.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record StockMovementResponse(
        String id,
        String productId,
        String variantId,
        String movementType,
        int quantityDelta,
        BigDecimal unitCost,
        String referenceCode,
        String note,
        LocalDateTime createdAt
) {
}
