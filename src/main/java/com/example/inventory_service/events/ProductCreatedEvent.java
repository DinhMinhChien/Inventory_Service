package com.example.inventory_service.events;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ProductCreatedEvent {
    private String productId ;
    private String shopId;
    private Integer quantity ;
    private BigDecimal price ;
    private int version ;
    private Boolean counted ;
}
