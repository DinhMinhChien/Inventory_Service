package com.example.inventory_service.events;

import java.math.BigDecimal;

public record ProductVariantSnapshot(String variantId, BigDecimal price) {
}
