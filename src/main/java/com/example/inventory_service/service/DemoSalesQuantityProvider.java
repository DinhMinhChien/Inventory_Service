package com.example.inventory_service.service;

import org.springframework.stereotype.Component;

import java.time.YearMonth;

@Component
public class DemoSalesQuantityProvider implements SalesQuantityProvider {
    private static final int[] SAMPLE_QUANTITIES = {34, 21, 13, 8, 5, 3};

    @Override
    public int getQuantitySold(String productId, YearMonth month) {
        YearMonth currentMonth = YearMonth.now();
        long monthIndex = month.getYear() * 12L + month.getMonthValue();
        long currentMonthIndex = currentMonth.getYear() * 12L + currentMonth.getMonthValue();
        int monthOffset = (int) Math.floorMod(monthIndex - currentMonthIndex, SAMPLE_QUANTITIES.length);
        int productIndex = Math.floorMod(productId.hashCode(), SAMPLE_QUANTITIES.length);
        return SAMPLE_QUANTITIES[(productIndex + monthOffset) % SAMPLE_QUANTITIES.length];
    }
}
