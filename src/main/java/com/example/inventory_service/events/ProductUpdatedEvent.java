package com.example.inventory_service.events;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

@Setter
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class ProductUpdatedEvent {
    private String productId;
    private BigDecimal price ;
    private Boolean counted ;
    private int version ;
    private List<ProductVariantSnapshot> variants;
    private String shopId;

    public ProductUpdatedEvent(
            String productId,
            BigDecimal price,
            Boolean counted,
            int version,
            List<ProductVariantSnapshot> variants) {
        this(productId, price, counted, version, variants, null);
    }
}
