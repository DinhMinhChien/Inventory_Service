package com.example.inventory_service.service;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

@Component
public class DemoLastSoldAtProvider implements LastSoldAtProvider {
    private static final int[] SAMPLE_AGE_DAYS = {15, 30, 45, 65, 75, 100};

    @Override
    public LocalDateTime getLastSoldAt(String productId, LocalDateTime inventoryCreatedAt) {
        LocalDate today = LocalDate.now();
        if (productId == null || inventoryCreatedAt == null
                || inventoryCreatedAt.toLocalDate().isAfter(today.minusDays(60))) {
            return null;
        }

        int sampleIndex = Math.floorMod(productId.hashCode(), SAMPLE_AGE_DAYS.length + 1);
        if (sampleIndex == 0) {
            return null;
        }

        long daysSinceCreation = Math.max(0, ChronoUnit.DAYS.between(inventoryCreatedAt.toLocalDate(), today));
        long sampleAge = Math.min(SAMPLE_AGE_DAYS[sampleIndex - 1], daysSinceCreation);
        return today.minusDays(sampleAge).atTime(12, 0);
    }
}
