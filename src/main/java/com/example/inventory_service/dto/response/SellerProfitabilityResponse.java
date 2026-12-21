package com.example.inventory_service.dto.response;

import java.math.BigDecimal;

public record SellerProfitabilityResponse(
        String reportingPeriod,
        boolean demoSalesData,
        BigDecimal monthlyPlatformFee,
        BigDecimal salesRevenue,
        BigDecimal costOfGoodsSold,
        BigDecimal grossProfit,
        BigDecimal netProfit,
        boolean costComplete
) {
}
