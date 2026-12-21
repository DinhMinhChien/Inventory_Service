package com.example.inventory_service.dto.response;

import java.math.BigDecimal;

public record ProductProfitabilityResponse(
        String productId,
        String variantId,
        int quantitySold,
        BigDecimal sellingPrice,
        BigDecimal salesRevenue,
        BigDecimal costOfGoodsSold,
        BigDecimal grossProfit,
        boolean costComplete
) {
}
