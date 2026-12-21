package com.example.inventory_service.service;

import com.example.inventory_service.dto.request.InventoryQuantityRequest;
import com.example.inventory_service.dto.request.MinimumStockRequest;
import com.example.inventory_service.dto.request.StockReceiptRequest;
import com.example.inventory_service.dto.request.VariantQuantityRequest;
import com.example.inventory_service.dto.response.InventoryItemResponse;
import com.example.inventory_service.dto.response.ProductProfitabilityResponse;
import com.example.inventory_service.dto.response.SellerProfitabilityResponse;
import com.example.inventory_service.dto.response.StockMovementResponse;
import com.example.inventory_service.events.ProductCreatedEvent;
import com.example.inventory_service.events.ProductUpdatedEvent;
import org.springframework.data.domain.Page;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

public interface InventoryService {
    void initializeInventory(ProductCreatedEvent event) ;
    Map<String,Integer> getQuantities(InventoryQuantityRequest request) ;
    Map<String,Integer> getVariantQuantities(VariantQuantityRequest request);
    void updateInfoSnapshotProduct(ProductUpdatedEvent event) ;
    List<InventoryItemResponse> getSellerInventory(String keycloakUserId);
    Page<StockMovementResponse> getSellerMovements(
            String keycloakUserId,
            String type,
            LocalDate fromDate,
            LocalDate toDate,
            List<String> productIds,
            int pageNumber,
            int pageSize);
    SellerProfitabilityResponse getSellerProfitability(String keycloakUserId, YearMonth month);
    List<ProductProfitabilityResponse> getSellerProductProfitability(
            String keycloakUserId, List<String> productIds, YearMonth month);
    void receiveStock(String keycloakUserId, StockReceiptRequest request);
    void updateMinimumStock(String keycloakUserId, String variantId, MinimumStockRequest request);
}
