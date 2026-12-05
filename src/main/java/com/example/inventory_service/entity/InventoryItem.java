package com.example.inventory_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.math.BigDecimal;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "inventory_items")
public class InventoryItem extends BaseEntity{
    @Id
    @UuidGenerator
    @Column(name = "id")
    private String id ;

    @Column(name = "product_id")
    private String productId ;

    @Column(name = "shop_id")
    private String shopId ;

    @Column(name = "quantity_on_hand")
    private Integer quantityOnHand ;

    @Column(name = "quantity_reserved")
    private Integer quantityReserved ;

    @org.hibernate.annotations.Generated
    @Column(name = "available")
    private Integer available ;

    @Column(name = "price")
    private BigDecimal price ;

    @Column(name = "counted")
    private Boolean counted ;

    @Column(name = "product_version")
    private int productVersion ;
}
