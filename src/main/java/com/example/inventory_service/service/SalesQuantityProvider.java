package com.example.inventory_service.service;

import java.time.YearMonth;

public interface SalesQuantityProvider {
    int getQuantitySold(String productId, YearMonth month);
}
