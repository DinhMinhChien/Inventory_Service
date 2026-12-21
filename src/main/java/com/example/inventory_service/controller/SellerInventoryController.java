package com.example.inventory_service.controller;

import com.example.inventory_service.common.BaseResponse;
import com.example.inventory_service.dto.request.MinimumStockRequest;
import com.example.inventory_service.dto.request.StockReceiptRequest;
import com.example.inventory_service.dto.response.InventoryItemResponse;
import com.example.inventory_service.dto.response.ProductProfitabilityResponse;
import com.example.inventory_service.dto.response.SellerProfitabilityResponse;
import com.example.inventory_service.dto.response.StockMovementResponse;
import com.example.inventory_service.service.InventoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/v1/seller/inventory")
@PreAuthorize("hasRole('SELLER')")
public class SellerInventoryController {
    private final InventoryService inventoryService;

    @GetMapping
    public ResponseEntity<BaseResponse<List<InventoryItemResponse>>> getInventory(
            @RequestHeader("X-Keycloak-User-Id") String keycloakUserId) {
        return ResponseEntity.ok(BaseResponse.ofSuccess(
                inventoryService.getSellerInventory(keycloakUserId),
                "Lấy danh sách tồn kho thành công"));
    }

    @GetMapping("/movements")
    public ResponseEntity<BaseResponse<List<StockMovementResponse>>> getMovements(
            @RequestHeader("X-Keycloak-User-Id") String keycloakUserId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) List<String> productIds,
            @RequestParam(defaultValue = "1") int pageNumber,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ResponseEntity.ok(BaseResponse.ofSuccess(
                inventoryService.getSellerMovements(
                        keycloakUserId, type, fromDate, toDate, productIds, pageNumber, pageSize)));
    }

    @GetMapping("/profitability")
    public ResponseEntity<BaseResponse<SellerProfitabilityResponse>> getProfitability(
            @RequestHeader("X-Keycloak-User-Id") String keycloakUserId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return ResponseEntity.ok(BaseResponse.ofSuccess(
                inventoryService.getSellerProfitability(keycloakUserId, month),
                "Lấy báo cáo lợi nhuận thành công"));
    }

    @GetMapping("/profitability/products")
    public ResponseEntity<BaseResponse<List<ProductProfitabilityResponse>>> getProductProfitability(
            @RequestHeader("X-Keycloak-User-Id") String keycloakUserId,
            @RequestParam(required = false) List<String> productIds,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return ResponseEntity.ok(BaseResponse.ofSuccess(
                inventoryService.getSellerProductProfitability(keycloakUserId, productIds, month),
                "Lấy lợi nhuận theo trang sản phẩm thành công"));
    }

    @PostMapping("/receipts")
    public ResponseEntity<BaseResponse<String>> receiveStock(
            @RequestHeader("X-Keycloak-User-Id") String keycloakUserId,
            @Valid @RequestBody StockReceiptRequest request) {
        inventoryService.receiveStock(keycloakUserId, request);
        return ResponseEntity.ok(BaseResponse.ofSuccess("Nhập kho thành công"));
    }

    @PutMapping("/{variantId}/minimum-stock")
    public ResponseEntity<BaseResponse<String>> updateMinimumStock(
            @RequestHeader("X-Keycloak-User-Id") String keycloakUserId,
            @PathVariable String variantId,
            @Valid @RequestBody MinimumStockRequest request) {
        inventoryService.updateMinimumStock(keycloakUserId, variantId, request);
        return ResponseEntity.ok(BaseResponse.ofSuccess("Cập nhật ngưỡng tồn kho thành công"));
    }
}
