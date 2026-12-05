package com.example.inventory_service.repository;

import com.example.inventory_service.dto.ProductQuantityProjection;
import com.example.inventory_service.entity.InventoryItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import javax.crypto.spec.OAEPParameterSpec;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

public interface InventoryItemRepository extends JpaRepository<InventoryItem,String> {
    boolean existsByProductId(String productId);

    @Query("""
        SELECT COALESCE(SUM(i.price * i.quantityOnHand), 0)
        FROM InventoryItem i
        WHERE i.shopId = :shopId
          AND i.deleted = false
          AND i.counted = true
        """)
    BigDecimal sumInventoryValueByShopId(@Param("shopId") String shopId);

    @Query("""
        SELECT i.productId AS productId, i.quantityOnHand AS quantity
        FROM InventoryItem i
        WHERE i.productId IN :productIds
        """)
    List<ProductQuantityProjection>findQuantitiesByProductIds(@Param("productIds") Collection<String> productIds) ;

    InventoryItem findByProductIdAndDeletedFalse(String productId);

    @Modifying(clearAutomatically = true)
    @Query("""
        update InventoryItem i
           set i.price = :price,
               i.counted = :counted,
               i.productVersion = :version
         where i.productId = :productId
           and i.deleted = false
           and i.productVersion < :version
        """)
    int applySnapshot(@Param("productId") String productId,
                      @Param("price") BigDecimal price,
                      @Param("counted") boolean counted,
                      @Param("version") int version);
}
