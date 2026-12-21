package com.example.inventory_service.service;

import java.time.LocalDateTime;

public interface LastSoldAtProvider {
    LocalDateTime getLastSoldAt(String productId, LocalDateTime inventoryCreatedAt);
}
