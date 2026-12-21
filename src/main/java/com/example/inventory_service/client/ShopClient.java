package com.example.inventory_service.client;

import com.example.inventory_service.common.BaseResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "shop-service")
public interface ShopClient {
    @GetMapping("/v1/internal/shops")
    BaseResponse<String> findShopIdByKeycloakUserId(@RequestParam String keycloakUserId);
}
