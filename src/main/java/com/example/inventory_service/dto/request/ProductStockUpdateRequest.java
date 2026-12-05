package com.example.inventory_service.dto.request;

import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ProductStockUpdateRequest {
    @Min(value = 0,message = "Số lượng sản phẩm phải không âm")
    private Integer stock ;
}
