package com.example.inventory_service.service;

import com.example.inventory_service.dto.request.InventoryQuantityRequest;
import com.example.inventory_service.dto.request.ProductStockUpdateRequest;
import com.example.inventory_service.events.ProductCreatedEvent;
import com.example.inventory_service.events.ProductUpdatedEvent;

import java.math.BigDecimal;
import java.util.Map;

public interface InventoryService {
    void initializeInventory(ProductCreatedEvent event) ;
    Map<String,Integer> getQuantities(InventoryQuantityRequest request) ;
    BigDecimal getInventoryValue(String shopId);
    void updateStockProduct(String productId, ProductStockUpdateRequest request) ;
    void updateInfoSnapshotProduct(ProductUpdatedEvent event) ;
}
