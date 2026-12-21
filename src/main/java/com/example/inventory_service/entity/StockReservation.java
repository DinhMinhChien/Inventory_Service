package com.example.inventory_service.entity;

import com.example.inventory_service.common.ReservationStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;

import java.time.LocalDateTime;

@Entity
@Setter
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "stock_reservations")
public class StockReservation extends BaseEntity {
    @Id
    @UuidGenerator
    @Column(name = "id")
    private String id ;

    @Column(name = "order_id")
    private String orderId ;

    @Column(name = "product_id")
    private String productId ;

    @Column(name = "variant_id", nullable = false, length = 36)
    private String variantId;

    @Column(name = "quantity")
    private int quantity ;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private ReservationStatus status ;

    @CreatedDate
    @Column(name = "created_at")
    private LocalDateTime createdAt ;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt ;

}
