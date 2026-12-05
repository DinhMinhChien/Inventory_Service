package com.example.inventory_service.exception;

import lombok.Getter;

@Getter
public class InventoryItemNotReadyException extends RuntimeException {

    private final String productId;

    public InventoryItemNotReadyException(String productId) {
        super("Inventory item is not ready yet for productId: " + productId);
        this.productId = productId;
    }

    public InventoryItemNotReadyException(String productId, Throwable cause) {
        super("Inventory item is not ready yet for productId: " + productId, cause);
        this.productId = productId;
    }
}
