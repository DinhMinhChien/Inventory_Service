package com.example.inventory_service.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.AssertTrue;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class StockReceiptRequest {
    @Size(max = 36)
    private String productId;

    @Size(max = 36)
    private String variantId;

    @NotNull
    @Positive
    private Integer quantity;

    @NotNull
    @DecimalMin(value = "0.00")
    @Digits(integer = 15, fraction = 2)
    private BigDecimal unitCost;

    private LocalDateTime receivedAt;

    @Size(max = 100)
    private String referenceCode;

    @Size(max = 1000)
    private String note;

    @AssertTrue(message = "Cần cung cấp variantId hoặc productId")
    public boolean isInventoryTargetProvided() {
        return (variantId != null && !variantId.isBlank())
                || (productId != null && !productId.isBlank());
    }
}
