package com.example.inventory_service.controller;

import com.example.inventory_service.common.BaseResponse;
import com.example.inventory_service.dto.request.InventoryQuantityRequest;
import com.example.inventory_service.dto.request.VariantQuantityRequest;
import com.example.inventory_service.service.InventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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

    @PostMapping("/variant-quantities")
    public ResponseEntity<BaseResponse<Map<String, Integer>>> getVariantQuantities(
            @RequestBody VariantQuantityRequest request) {
        return ResponseEntity.ok(BaseResponse.ofSuccess(
                inventoryService.getVariantQuantities(request),
                "Lấy số lượng tồn kho theo biến thể thành công"));
    }

}
