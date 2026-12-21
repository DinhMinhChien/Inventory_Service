package com.example.inventory_service.service.implement;

import com.example.inventory_service.dto.ProductQuantityProjection;
import com.example.inventory_service.dto.StockBatchSummaryProjection;
import com.example.inventory_service.dto.request.MinimumStockRequest;
import com.example.inventory_service.dto.request.InventoryQuantityRequest;
import com.example.inventory_service.dto.request.StockReceiptRequest;
import com.example.inventory_service.dto.request.VariantQuantityRequest;
import com.example.inventory_service.dto.response.InventoryItemResponse;
import com.example.inventory_service.dto.response.ProductProfitabilityResponse;
import com.example.inventory_service.dto.response.SellerProfitabilityResponse;
import com.example.inventory_service.dto.response.StockMovementResponse;
import com.example.inventory_service.client.ShopClient;
import com.example.inventory_service.entity.InventoryItem;
import com.example.inventory_service.entity.StockBatch;
import com.example.inventory_service.entity.StockMovement;
import com.example.inventory_service.events.ProductCreatedEvent;
import com.example.inventory_service.events.ProductUpdatedEvent;
import com.example.inventory_service.events.ProductVariantSnapshot;
import com.example.inventory_service.exception.BusinessException;
import com.example.inventory_service.exception.InventoryItemNotReadyException;
import com.example.inventory_service.repository.InventoryItemRepository;
import com.example.inventory_service.repository.StockBatchRepository;
import com.example.inventory_service.repository.StockMovementRepository;
import com.example.inventory_service.service.InventoryService;
import com.example.inventory_service.service.LastSoldAtProvider;
import com.example.inventory_service.service.SalesQuantityProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryServiceImplement implements InventoryService {
    private static final int PROFITABILITY_SUMMARY_CHUNK_SIZE = 250;
    private static final Set<String> STOCK_AFFECTING_MOVEMENT_TYPES =
            Set.of("RECEIPT", "OPENING_BALANCE", "LEGACY_OPENING_BALANCE", "SALE", "RETURN", "ADJUSTMENT");

    private final InventoryItemRepository inventoryItemRepository ;
    private final StockBatchRepository stockBatchRepository;
    private final StockMovementRepository stockMovementRepository;
    private final ShopClient shopClient;
    private final SalesQuantityProvider salesQuantityProvider;
    private final LastSoldAtProvider lastSoldAtProvider;

    @Value("${seller.platform.monthly-fee-vnd}")
    private BigDecimal monthlyPlatformFee;

    @Override
    @Transactional
    public void initializeInventory(ProductCreatedEvent event) {
        if (event.getProductId() == null || event.getShopId() == null) {
            throw new IllegalArgumentException("ProductCreatedEvent thiếu productId hoặc shopId");
        }

        int quantity = event.getQuantity() == null ? 0 : event.getQuantity();
        if (quantity < 0) {
            throw new IllegalArgumentException("Số lượng ban đầu không được âm: " + quantity);
        }

        if (event.getVariants() != null && event.getVariants().isEmpty()) {
            if (quantity > 0) {
                throw new IllegalArgumentException("Không thể tạo tồn kho khi sản phẩm chưa có biến thể");
            }
            return;
        }
        List<ProductVariantSnapshot> variants = event.getVariants() == null
                ? List.of(new ProductVariantSnapshot(event.getProductId(), event.getPrice()))
                : event.getVariants();
        if (variants.size() > 1 && quantity > 0) {
            throw new IllegalArgumentException("Không thể phân bổ tồn kho ban đầu cho nhiều biến thể");
        }

        for (ProductVariantSnapshot variant : variants) {
            if (inventoryItemRepository.existsByVariantId(variant.variantId())) {
                continue;
            }
            int variantQuantity = variants.size() == 1 ? quantity : 0;
            InventoryItem item = new InventoryItem();
            item.setProductId(event.getProductId());
            item.setVariantId(variant.variantId());
            item.setShopId(event.getShopId());
            item.setQuantityOnHand(variantQuantity);
            item.setQuantityReserved(0);
            item.setMinimumStock(5);
            item.setPrice(variant.price() == null ? event.getPrice() : variant.price());
            item.setCounted(Boolean.TRUE.equals(event.getCounted()));
            item.setProductVersion(event.getVersion());
            inventoryItemRepository.saveAndFlush(item);

            if (variantQuantity > 0) {
                StockBatch batch = new StockBatch();
                batch.setProductId(item.getProductId());
                batch.setVariantId(item.getVariantId());
                batch.setShopId(item.getShopId());
                batch.setQuantityReceived(variantQuantity);
                batch.setQuantityRemaining(variantQuantity);
                batch.setReferenceCode("LEGACY_OPENING_BALANCE");
                batch.setNote("Giá vốn và ngày nhập chưa được cung cấp trong sự kiện tạo sản phẩm");
                stockBatchRepository.save(batch);

                StockMovement movement = new StockMovement();
                movement.setProductId(item.getProductId());
                movement.setVariantId(item.getVariantId());
                movement.setShopId(item.getShopId());
                movement.setBatchId(batch.getId());
                movement.setMovementType("OPENING_BALANCE");
                movement.setQuantityDelta(variantQuantity);
                movement.setReferenceCode(batch.getReferenceCode());
                movement.setNote(batch.getNote());
                stockMovementRepository.save(movement);
            }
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
    @Transactional(readOnly = true)
    public Map<String, Integer> getVariantQuantities(VariantQuantityRequest request) {
        if (request.getVariantIds() == null || request.getVariantIds().isEmpty()) {
            return Map.of();
        }
        return inventoryItemRepository.findQuantitiesByVariantIds(request.getVariantIds().stream().distinct().toList())
                .stream()
                .collect(Collectors.toMap(
                        projection -> projection.getVariantId(),
                        projection -> projection.getQuantity()));
    }

    @Override
    @Transactional
    public void updateInfoSnapshotProduct(ProductUpdatedEvent event) {
        if (event.getProductId() == null || event.getPrice() == null) {
            throw new IllegalArgumentException("ProductUpdatedEvent thiếu productId hoặc price");
        }

        List<ProductVariantSnapshot> variants = event.getVariants();
        if (variants != null && !variants.isEmpty()) {
            for (ProductVariantSnapshot variant : variants) {
                int updated = inventoryItemRepository.applyVariantSnapshot(
                        variant.variantId(),
                        variant.price() == null ? event.getPrice() : variant.price(),
                        Boolean.TRUE.equals(event.getCounted()),
                        event.getVersion());
                if (updated == 0 && !inventoryItemRepository.existsByVariantId(variant.variantId())) {
                    if (event.getShopId() == null) {
                        throw new InventoryItemNotReadyException(variant.variantId());
                    }
                    InventoryItem item = new InventoryItem();
                    item.setProductId(event.getProductId());
                    item.setVariantId(variant.variantId());
                    item.setShopId(event.getShopId());
                    item.setQuantityOnHand(0);
                    item.setQuantityReserved(0);
                    item.setMinimumStock(5);
                    item.setPrice(variant.price() == null ? event.getPrice() : variant.price());
                    item.setCounted(Boolean.TRUE.equals(event.getCounted()));
                    item.setProductVersion(event.getVersion());
                    inventoryItemRepository.saveAndFlush(item);
                }
            }
            return;
        }

        int updated = inventoryItemRepository.applySnapshot(
                event.getProductId(),
                event.getPrice(),
                Boolean.TRUE.equals(event.getCounted()),
                event.getVersion());
        if (updated == 0 && !inventoryItemRepository.existsByProductId(event.getProductId())) {
            throw new InventoryItemNotReadyException(event.getProductId());
        }
        if (updated == 0) {
            log.debug("Bỏ qua product-updated productId={}, version={}", event.getProductId(), event.getVersion());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<InventoryItemResponse> getSellerInventory(String keycloakUserId) {
        String shopId = resolveShopId(keycloakUserId);
        List<InventoryItem> items = inventoryItemRepository.findByShopIdAndDeletedFalseOrderByUpdatedAtDesc(shopId);
        if (items.isEmpty()) {
            return List.of();
        }

        List<String> variantIds = items.stream().map(InventoryItem::getVariantId).toList();
        Map<String, StockBatchSummaryProjection> summaries = stockBatchRepository
                .summarizeByVariantIds(variantIds)
                .stream()
                .collect(Collectors.toMap(StockBatchSummaryProjection::getVariantId, summary -> summary));
        Map<String, StockBatch> latestBatches = new HashMap<>();
        stockBatchRepository
                .findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtDescIdDesc(
                        shopId,
                        variantIds)
                .forEach(batch -> latestBatches.putIfAbsent(batch.getVariantId(), batch));

        return items.stream().map(item -> {
            int onHand = Objects.requireNonNullElse(item.getQuantityOnHand(), 0);
            int reserved = Objects.requireNonNullElse(item.getQuantityReserved(), 0);
            int available = Objects.requireNonNullElse(item.getAvailable(), onHand - reserved);
            int minimum = Objects.requireNonNullElse(item.getMinimumStock(), 5);
            StockBatchSummaryProjection summary = summaries.get(item.getVariantId());
            StockBatch latestBatch = latestBatches.get(item.getVariantId());
            return new InventoryItemResponse(
                    item.getProductId(),
                    item.getVariantId(),
                    onHand,
                    reserved,
                    available,
                    minimum,
                    available <= minimum,
                    summary == null ? BigDecimal.ZERO : summary.getInventoryCost(),
                    averageUnitCost(summary, onHand),
                    latestBatch == null ? null : latestBatch.getUnitCost(),
                    summary == null ? null : summary.getLatestReceivedAt(),
                    item.getLastSoldAt() != null
                            ? item.getLastSoldAt()
                            : lastSoldAtProvider.getLastSoldAt(item.getVariantId(), item.getCreatedAt()),
                    summary == null ? null : summary.getFirstReceivedAt()
            );
        }).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockMovementResponse> getSellerMovements(
            String keycloakUserId,
            String type,
            LocalDate fromDate,
            LocalDate toDate,
            List<String> productIds,
            int pageNumber,
            int pageSize) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BusinessException("Ngày bắt đầu không được sau ngày kết thúc");
        }

        String shopId = resolveShopId(keycloakUserId);
        int boundedPage = Math.max(1, pageNumber);
        int boundedPageSize = Math.min(100, Math.max(1, pageSize));
        var pageable = PageRequest.of(
                boundedPage - 1,
                boundedPageSize,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        List<String> filteredProductIds = productIds == null
                ? null
                : productIds.stream().filter(Objects::nonNull).distinct().toList();
        if (filteredProductIds != null && filteredProductIds.isEmpty()) {
            return Page.empty(pageable);
        }

        Specification<StockMovement> specification = (root, query, criteriaBuilder) -> criteriaBuilder.and(
                criteriaBuilder.equal(root.get("shopId"), shopId),
                criteriaBuilder.isFalse(root.get("deleted")));
        String normalizedType = type == null || type.isBlank()
                ? null
                : type.trim().toUpperCase(java.util.Locale.ROOT);
        if (normalizedType == null) {
            specification = specification.and(
                    (root, query, criteriaBuilder) -> root.get("movementType").in(STOCK_AFFECTING_MOVEMENT_TYPES));
        } else {
            specification = specification.and((root, query, criteriaBuilder) ->
                    criteriaBuilder.equal(root.get("movementType"), normalizedType));
        }
        if (fromDate != null) {
            LocalDateTime from = fromDate.atStartOfDay();
            specification = specification.and((root, query, criteriaBuilder) ->
                    criteriaBuilder.greaterThanOrEqualTo(root.get("createdAt"), from));
        }
        if (toDate != null) {
            LocalDateTime toExclusive = toDate.plusDays(1).atStartOfDay();
            specification = specification.and((root, query, criteriaBuilder) ->
                    criteriaBuilder.lessThan(root.get("createdAt"), toExclusive));
        }
        if (filteredProductIds != null) {
            specification = specification.and((root, query, criteriaBuilder) ->
                    root.get("productId").in(filteredProductIds));
        }

        return stockMovementRepository.findAll(specification, pageable).map(movement ->
                new StockMovementResponse(
                        movement.getId(),
                        movement.getProductId(),
                        movement.getVariantId(),
                        movement.getMovementType(),
                        movement.getQuantityDelta(),
                        movement.getUnitCost(),
                        movement.getReferenceCode(),
                        movement.getNote(),
                        movement.getCreatedAt()));
    }

    @Override
    @Transactional(readOnly = true)
    public SellerProfitabilityResponse getSellerProfitability(String keycloakUserId, YearMonth requestedMonth) {
        YearMonth month = Objects.requireNonNullElseGet(requestedMonth, YearMonth::now);
        String shopId = resolveShopId(keycloakUserId);
        BigDecimal salesRevenue = BigDecimal.ZERO;
        BigDecimal costOfGoodsSold = BigDecimal.ZERO;
        boolean costComplete = true;
        int pageNumber = 0;
        Slice<InventoryItem> itemPage;
        do {
            itemPage = inventoryItemRepository.findAllByShopIdAndDeletedFalseOrderByUpdatedAtDescProductIdAsc(
                    shopId,
                    PageRequest.of(pageNumber++, PROFITABILITY_SUMMARY_CHUNK_SIZE));
            List<InventoryItem> items = itemPage.getContent();
            List<String> variantIds = items.stream().map(InventoryItem::getVariantId).toList();
            Map<String, List<StockBatch>> batchesByVariant = new HashMap<>();
            if (!variantIds.isEmpty()) {
                stockBatchRepository
                        .findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtAscIdAsc(shopId, variantIds)
                        .forEach(batch -> batchesByVariant
                                .computeIfAbsent(batch.getVariantId(), ignored -> new java.util.ArrayList<>())
                                .add(batch));
            }

            for (InventoryItem item : items) {
                ProductProfitabilityResponse product = calculateProductProfitability(
                        item,
                        batchesByVariant.getOrDefault(item.getVariantId(), List.of()),
                        month);
                salesRevenue = salesRevenue.add(product.salesRevenue());
                if (!product.costComplete()) {
                    costComplete = false;
                } else {
                    costOfGoodsSold = costOfGoodsSold.add(product.costOfGoodsSold());
                }
            }
        } while (itemPage.hasNext());

        BigDecimal totalCostOfGoodsSold = costComplete ? costOfGoodsSold : null;
        BigDecimal grossProfit = costComplete ? salesRevenue.subtract(totalCostOfGoodsSold) : null;
        BigDecimal netProfit = costComplete ? grossProfit.subtract(monthlyPlatformFee) : null;

        return new SellerProfitabilityResponse(
                month.toString(),
                true,
                monthlyPlatformFee,
                salesRevenue,
                totalCostOfGoodsSold,
                grossProfit,
                netProfit,
                costComplete
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductProfitabilityResponse> getSellerProductProfitability(
            String keycloakUserId,
            List<String> requestedProductIds,
            YearMonth requestedMonth) {
        YearMonth month = Objects.requireNonNullElseGet(requestedMonth, YearMonth::now);
        String shopId = resolveShopId(keycloakUserId);
        if (requestedProductIds == null || requestedProductIds.isEmpty()) {
            return List.of();
        }
        if (requestedProductIds.size() > 50) {
            throw new BusinessException("Mỗi lần chỉ có thể yêu cầu tối đa 50 sản phẩm");
        }

        List<String> productIds = new LinkedHashSet<>(requestedProductIds).stream()
                .filter(Objects::nonNull)
                .filter(productId -> !productId.isBlank())
                .toList();
        if (productIds.isEmpty()) {
            return List.of();
        }

        List<InventoryItem> items = inventoryItemRepository
                .findByShopIdAndProductIdInAndDeletedFalse(shopId, productIds);
        List<String> variantIds = items.stream().map(InventoryItem::getVariantId).toList();
        if (variantIds.isEmpty()) {
            return List.of();
        }

        Map<String, List<StockBatch>> batchesByVariant = new HashMap<>();
        stockBatchRepository.findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtAscIdAsc(shopId, variantIds)
                .forEach(batch -> batchesByVariant
                        .computeIfAbsent(batch.getVariantId(), ignored -> new java.util.ArrayList<>())
                        .add(batch));
        Map<String, ProductProfitabilityResponse> profitabilityByVariant = items.stream()
                .collect(Collectors.toMap(
                        InventoryItem::getVariantId,
                        item -> calculateProductProfitability(
                                item,
                                batchesByVariant.getOrDefault(item.getVariantId(), List.of()),
                                month)));

        return items.stream()
                .map(item -> profitabilityByVariant.get(item.getVariantId()))
                .filter(Objects::nonNull)
                .toList();
    }

    @Override
    @Transactional
    public void receiveStock(String keycloakUserId, StockReceiptRequest request) {
        String shopId = resolveShopId(keycloakUserId);
        InventoryItem item = request.getVariantId() != null && !request.getVariantId().isBlank()
                ? requireInventoryVariantForUpdate(request.getVariantId(), shopId)
                : requireInventoryItemForUpdate(request.getProductId(), shopId);
        int updatedQuantity;
        try {
            updatedQuantity = Math.addExact(Objects.requireNonNullElse(item.getQuantityOnHand(), 0), request.getQuantity());
        } catch (ArithmeticException exception) {
            throw new BusinessException("Tổng số lượng tồn kho vượt giới hạn cho phép");
        }

        LocalDateTime receivedAt = Objects.requireNonNullElseGet(request.getReceivedAt(), LocalDateTime::now);
        StockBatch batch = new StockBatch();
        batch.setProductId(item.getProductId());
        batch.setVariantId(item.getVariantId());
        batch.setShopId(shopId);
        batch.setQuantityReceived(request.getQuantity());
        batch.setQuantityRemaining(request.getQuantity());
        batch.setUnitCost(request.getUnitCost());
        batch.setReceivedAt(receivedAt);
        batch.setReferenceCode(trimToNull(request.getReferenceCode()));
        batch.setNote(trimToNull(request.getNote()));
        stockBatchRepository.save(batch);

        item.setQuantityOnHand(updatedQuantity);
        inventoryItemRepository.save(item);

        StockMovement movement = new StockMovement();
        movement.setProductId(item.getProductId());
        movement.setVariantId(item.getVariantId());
        movement.setShopId(shopId);
        movement.setBatchId(batch.getId());
        movement.setMovementType("RECEIPT");
        movement.setQuantityDelta(request.getQuantity());
        movement.setUnitCost(request.getUnitCost());
        movement.setReferenceCode(batch.getReferenceCode());
        movement.setNote(batch.getNote());
        stockMovementRepository.save(movement);
    }

    @Override
    @Transactional
    public void updateMinimumStock(String keycloakUserId, String variantId, MinimumStockRequest request) {
        String shopId = resolveShopId(keycloakUserId);
        InventoryItem item = requireInventoryVariantForUpdate(variantId, shopId);
        item.setMinimumStock(request.getMinimumStock());
        inventoryItemRepository.save(item);
    }

    private String resolveShopId(String keycloakUserId) {
        if (keycloakUserId == null || keycloakUserId.isBlank()) {
            throw new BusinessException("Không xác định được tài khoản người bán");
        }
        var response = shopClient.findShopIdByKeycloakUserId(keycloakUserId);
        String shopId = response == null || response.getData() == null ? null : response.getData().trim();
        if (response == null
                || response.getMeta() == null
                || response.getMeta().getCode() != 200
                || shopId == null
                || shopId.isBlank()) {
            throw new BusinessException("Không tìm thấy gian hàng của người bán");
        }
        return shopId;
    }

    private BigDecimal averageUnitCost(StockBatchSummaryProjection summary, int quantityOnHand) {
        if (summary == null || quantityOnHand <= 0) {
            return null;
        }

        long quantityRemaining = Objects.requireNonNullElse(summary.getQuantityRemaining(), 0L);
        long unpricedQuantityRemaining = Objects.requireNonNullElse(
                summary.getUnpricedQuantityRemaining(),
                0L
        );
        if (quantityRemaining != quantityOnHand || unpricedQuantityRemaining > 0) {
            return null;
        }

        return Objects.requireNonNullElse(summary.getInventoryCost(), BigDecimal.ZERO)
                .divide(BigDecimal.valueOf(quantityOnHand), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal averageUnitCost(List<StockBatch> batches, int quantityOnHand) {
        if (quantityOnHand <= 0) {
            return null;
        }

        long quantityRemaining = 0;
        BigDecimal inventoryCost = BigDecimal.ZERO;
        for (StockBatch batch : batches) {
            int batchQuantityRemaining = Objects.requireNonNullElse(batch.getQuantityRemaining(), 0);
            if (batchQuantityRemaining <= 0) {
                continue;
            }
            if (batch.getUnitCost() == null) {
                return null;
            }
            quantityRemaining += batchQuantityRemaining;
            inventoryCost = inventoryCost.add(
                    batch.getUnitCost().multiply(BigDecimal.valueOf(batchQuantityRemaining)));
        }
        if (quantityRemaining != quantityOnHand) {
            return null;
        }

        return inventoryCost.divide(BigDecimal.valueOf(quantityOnHand), 2, RoundingMode.HALF_UP);
    }

    private InventoryItem requireInventoryItemForUpdate(String productId, String shopId) {
        List<InventoryItem> productItems =
                inventoryItemRepository.findByShopIdAndProductIdInAndDeletedFalse(shopId, List.of(productId));
        if (productItems.size() != 1) {
            throw new BusinessException(productItems.isEmpty()
                    ? "Sản phẩm chưa có trong kho của cửa hàng này"
                    : "Sản phẩm có nhiều biến thể; cần chỉ định variantId");
        }
        return requireInventoryVariantForUpdate(productItems.getFirst().getVariantId(), shopId);
    }

    private InventoryItem requireInventoryVariantForUpdate(String variantId, String shopId) {
        return inventoryItemRepository.findForUpdateByVariantIdAndShopId(variantId, shopId)
                .orElseThrow(() -> new BusinessException("Biến thể chưa có trong kho của cửa hàng này"));
    }

    private ProductProfitabilityResponse calculateProductProfitability(
            InventoryItem item,
            List<StockBatch> batches,
            YearMonth month) {
        int quantitySold = Boolean.TRUE.equals(item.getCounted())
                ? salesQuantityProvider.getQuantitySold(item.getVariantId(), month)
                : 0;
        BigDecimal sellingPrice = Objects.requireNonNullElse(item.getPrice(), BigDecimal.ZERO);
        BigDecimal salesRevenue = sellingPrice.multiply(BigDecimal.valueOf(quantitySold));
        if (quantitySold == 0) {
            return new ProductProfitabilityResponse(
                    item.getProductId(),
                    item.getVariantId(),
                    quantitySold,
                    sellingPrice,
                    salesRevenue,
                    BigDecimal.ZERO,
                    salesRevenue,
                    true
            );
        }

        BigDecimal averageCost = averageUnitCost(batches, Objects.requireNonNullElse(item.getQuantityOnHand(), 0));
        if (averageCost == null) {
            return new ProductProfitabilityResponse(
                    item.getProductId(),
                    item.getVariantId(),
                    quantitySold,
                    sellingPrice,
                    salesRevenue,
                    null,
                    null,
                    false
            );
        }

        BigDecimal costOfGoodsSold = averageCost.multiply(BigDecimal.valueOf(quantitySold));
        return new ProductProfitabilityResponse(
                item.getProductId(),
                item.getVariantId(),
                quantitySold,
                sellingPrice,
                salesRevenue,
                costOfGoodsSold,
                salesRevenue.subtract(costOfGoodsSold),
                true
        );
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
