package com.example.inventory_service.repository;

import com.example.inventory_service.dto.ProductQuantityProjection;
import com.example.inventory_service.dto.VariantQuantityProjection;
import com.example.inventory_service.entity.InventoryItem;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InventoryItemRepository extends JpaRepository<InventoryItem,String> {
    boolean existsByProductId(String productId);
    boolean existsByVariantId(String variantId);

    @Query("""
        SELECT i.productId AS productId, SUM(i.quantityOnHand) AS quantity
        FROM InventoryItem i
        WHERE i.productId IN :productIds
          AND i.deleted = false
        GROUP BY i.productId
        """)
    List<ProductQuantityProjection>findQuantitiesByProductIds(@Param("productIds") Collection<String> productIds) ;

    @Query("""
        SELECT i.variantId AS variantId, i.available AS quantity
        FROM InventoryItem i
        WHERE i.variantId IN :variantIds
          AND i.deleted = false
        """)
    List<VariantQuantityProjection> findQuantitiesByVariantIds(
            @Param("variantIds") Collection<String> variantIds);

    InventoryItem findByVariantIdAndDeletedFalse(String variantId);

    InventoryItem findByProductIdAndDeletedFalse(String productId);

    List<InventoryItem> findByShopIdAndDeletedFalseOrderByUpdatedAtDesc(String shopId);

    Slice<InventoryItem> findAllByShopIdAndDeletedFalseOrderByUpdatedAtDescProductIdAsc(
            String shopId,
            Pageable pageable);

    List<InventoryItem> findByShopIdAndProductIdInAndDeletedFalse(String shopId, Collection<String> productIds);
    List<InventoryItem> findByShopIdAndVariantIdInAndDeletedFalse(String shopId, Collection<String> variantIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT i FROM InventoryItem i
        WHERE i.productId = :productId
          AND i.shopId = :shopId
          AND i.deleted = false
        """)
    Optional<InventoryItem> findForUpdateByProductIdAndShopId(
            @Param("productId") String productId,
            @Param("shopId") String shopId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT i FROM InventoryItem i
        WHERE i.variantId = :variantId
          AND i.shopId = :shopId
          AND i.deleted = false
        """)
    Optional<InventoryItem> findForUpdateByVariantIdAndShopId(
            @Param("variantId") String variantId,
            @Param("shopId") String shopId);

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

    @Modifying(clearAutomatically = true)
    @Query("""
        update InventoryItem i
           set i.price = :price,
               i.counted = :counted,
               i.productVersion = :version
         where i.variantId = :variantId
           and i.deleted = false
           and i.productVersion < :version
        """)
    int applyVariantSnapshot(@Param("variantId") String variantId,
                             @Param("price") BigDecimal price,
                             @Param("counted") boolean counted,
                             @Param("version") int version);
}
