package com.example.inventory_service.controller;

import com.example.inventory_service.common.BaseResponse;
import com.example.inventory_service.dto.request.InventoryQuantityRequest;
import com.example.inventory_service.dto.request.ProductStockUpdateRequest;
import com.example.inventory_service.service.InventoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/v1/internal/inventory")
public class InventoryController {
    private final InventoryService inventoryService ;

    @PostMapping("/quantities")
    public ResponseEntity<BaseResponse<Map<String,Integer>>> getQuantities(@RequestBody InventoryQuantityRequest request ) {
        Map<String,Integer> responses = inventoryService.getQuantities(request) ;
        return ResponseEntity.ok(BaseResponse.ofSuccess(responses,"Lấy số lượng sản phẩm thành công")) ;
    }

    @GetMapping("/shops/{shopId}/value")
    public ResponseEntity<BaseResponse<BigDecimal>> getInventoryValue(@PathVariable String shopId) {
        BigDecimal value = inventoryService.getInventoryValue(shopId);
        return ResponseEntity.ok(BaseResponse.ofSuccess(value, "Lấy giá trị tồn kho thành công"));
    }

    @PutMapping("/product/{productId}")
    public ResponseEntity<BaseResponse<String>> updateStockProduct(
            @PathVariable("productId") String productId,
            @Valid @RequestBody ProductStockUpdateRequest request) { // Thêm @Valid và @RequestBody
        inventoryService.updateStockProduct(productId, request);
        return ResponseEntity.ok(BaseResponse.ofSuccess("Cập nhật số lượng cho sản phẩm thành công"));
    }




}
