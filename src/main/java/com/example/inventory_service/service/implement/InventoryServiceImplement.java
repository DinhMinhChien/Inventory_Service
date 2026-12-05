package com.example.inventory_service.service.implement;

import com.example.inventory_service.dto.ProductQuantityProjection;
import com.example.inventory_service.dto.request.InventoryQuantityRequest;
import com.example.inventory_service.dto.request.ProductStockUpdateRequest;
import com.example.inventory_service.entity.InventoryItem;
import com.example.inventory_service.events.ProductCreatedEvent;
import com.example.inventory_service.events.ProductUpdatedEvent;
import com.example.inventory_service.exception.BusinessException;
import com.example.inventory_service.exception.InventoryItemNotReadyException;
import com.example.inventory_service.repository.InventoryItemRepository;
import com.example.inventory_service.service.InventoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryServiceImplement implements InventoryService {
    private final InventoryItemRepository inventoryItemRepository ;
    @Override
    public void initializeInventory(ProductCreatedEvent event) {
        if (event.getProductId() == null || event.getShopId() == null) {
            throw new IllegalArgumentException("ProductCreatedEvent thiếu productId hoặc shopId");
        }

        int quantity = event.getQuantity() == null ? 0 : event.getQuantity();
        if (quantity < 0) {
            throw new IllegalArgumentException("Số lượng ban đầu không được âm: " + quantity);
        }

        if (inventoryItemRepository.existsByProductId(event.getProductId())) {
            return; // event trùng hoặc retry
        }

        InventoryItem item = new InventoryItem();
        item.setProductId(event.getProductId());
        item.setShopId(event.getShopId());
        item.setQuantityOnHand(quantity);
        item.setQuantityReserved(0);
        item.setPrice(event.getPrice());
        item.setCounted(Boolean.TRUE.equals(event.getCounted()));
        item.setProductVersion(event.getVersion());   // đã đổi tên từ setVersion

        try {
            inventoryItemRepository.saveAndFlush(item);
        } catch (DataIntegrityViolationException e) {
            // Hai consumer cùng tạo một lúc, bên kia đã thắng -> bỏ qua
            log.info("InventoryItem cho productId={} đã tồn tại, bỏ qua event trùng", event.getProductId());
        }
    }

    @Override
    public Map<String,Integer> getQuantities(InventoryQuantityRequest request) {
        List<String> productIds = request.getProductIds().stream().distinct().toList();
        Map<String, Integer> quantityMap = inventoryItemRepository.findQuantitiesByProductIds(productIds)
                .stream()
                .collect(Collectors.toMap(
                        ProductQuantityProjection::getProductId,
                        ProductQuantityProjection::getQuantity));
        return quantityMap ;
    }

    @Override
    public BigDecimal getInventoryValue(String shopId) {
        return inventoryItemRepository.sumInventoryValueByShopId(shopId);
    }

    @Override
    public void updateStockProduct(String productId, ProductStockUpdateRequest request) {
        InventoryItem item = inventoryItemRepository.findByProductIdAndDeletedFalse(productId) ;
        if (item == null) throw new BusinessException("Không tồn tại sản phẩm trong kho") ;
        if (request.getStock() < item.getQuantityReserved()) {
            throw new BusinessException("Cập nhật thất bại do số lượng sản phẩm mới không đủ cho đơn đặt trước ") ;
        }
        item.setQuantityOnHand(request.getStock());
        inventoryItemRepository.save(item) ;
    }

    @Override
    @Transactional
    public void updateInfoSnapshotProduct(ProductUpdatedEvent event) {
        if (event.getProductId() == null || event.getPrice() == null) {
            throw new IllegalArgumentException("ProductUpdatedEvent thiếu productId hoặc price");
        }

        int updated = inventoryItemRepository.applySnapshot(
                event.getProductId(),
                event.getPrice(),
                Boolean.TRUE.equals(event.getCounted()),
                event.getVersion());

        if (updated == 0) {
            if (!inventoryItemRepository.existsByProductId(event.getProductId())) {
                // product-created chưa được xử lý -> ném để retry có backoff, hết lượt thì vào DLT
                throw new InventoryItemNotReadyException(event.getProductId());
            }
            // Item đã tồn tại mà không có dòng nào được cập nhật: event cũ, event trùng,
            // hoặc item đã bị xóa mềm -> bỏ qua
            log.debug("Bỏ qua product-updated productId={}, version={}", event.getProductId(), event.getVersion());
        }
    }
}
