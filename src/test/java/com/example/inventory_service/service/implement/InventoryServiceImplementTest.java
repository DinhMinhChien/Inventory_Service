package com.example.inventory_service.service.implement;

import com.example.inventory_service.client.ShopClient;
import com.example.inventory_service.common.BaseResponse;
import com.example.inventory_service.dto.StockBatchSummaryProjection;
import com.example.inventory_service.dto.request.StockReceiptRequest;
import com.example.inventory_service.dto.response.InventoryItemResponse;
import com.example.inventory_service.dto.response.StockMovementResponse;
import com.example.inventory_service.entity.InventoryItem;
import com.example.inventory_service.entity.StockBatch;
import com.example.inventory_service.entity.StockMovement;
import com.example.inventory_service.events.ProductCreatedEvent;
import com.example.inventory_service.events.ProductUpdatedEvent;
import com.example.inventory_service.events.ProductVariantSnapshot;
import com.example.inventory_service.dto.response.SellerProfitabilityResponse;
import com.example.inventory_service.exception.BusinessException;
import com.example.inventory_service.repository.InventoryItemRepository;
import com.example.inventory_service.repository.StockBatchRepository;
import com.example.inventory_service.repository.StockMovementRepository;
import com.example.inventory_service.service.SalesQuantityProvider;
import com.example.inventory_service.service.LastSoldAtProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.SliceImpl;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceImplementTest {
    private static final YearMonth REPORT_MONTH = YearMonth.of(2026, 1);

    @Mock
    private InventoryItemRepository inventoryItemRepository;

    @Mock
    private StockBatchRepository stockBatchRepository;

    @Mock
    private StockMovementRepository stockMovementRepository;

    @Mock
    private ShopClient shopClient;

    @Mock
    private SalesQuantityProvider salesQuantityProvider;

    @Mock
    private LastSoldAtProvider lastSoldAtProvider;

    @InjectMocks
    private InventoryServiceImplement inventoryService;

    @Test
    void initializeInventoryCreatesOneStockRecordPerVariantWithItsPrice() {
        ProductCreatedEvent event = new ProductCreatedEvent(
                "product-1",
                "shop-1",
                0,
                new BigDecimal("100"),
                2,
                false,
                List.of(
                        new ProductVariantSnapshot("variant-s", new BigDecimal("120")),
                        new ProductVariantSnapshot("variant-m", new BigDecimal("130"))));

        inventoryService.initializeInventory(event);

        ArgumentCaptor<InventoryItem> itemCaptor = ArgumentCaptor.forClass(InventoryItem.class);
        verify(inventoryItemRepository, times(2)).saveAndFlush(itemCaptor.capture());
        assertEquals(List.of("variant-s", "variant-m"),
                itemCaptor.getAllValues().stream().map(InventoryItem::getVariantId).toList());
        assertEquals(List.of(new BigDecimal("120"), new BigDecimal("130")),
                itemCaptor.getAllValues().stream().map(InventoryItem::getPrice).toList());
        assertEquals(List.of("product-1", "product-1"),
                itemCaptor.getAllValues().stream().map(InventoryItem::getProductId).toList());
    }

    @Test
    void initializeInventoryDoesNotCreateStockBeforeFirstVariantExists() {
        ProductCreatedEvent event = new ProductCreatedEvent(
                "product-1",
                "shop-1",
                0,
                new BigDecimal("100"),
                1,
                false,
                List.of());

        inventoryService.initializeInventory(event);

        verify(inventoryItemRepository, never()).saveAndFlush(any());
    }

    @Test
    void initializeInventoryRejectsPositiveQuantityWithoutVariants() {
        ProductCreatedEvent event = new ProductCreatedEvent(
                "product-1",
                "shop-1",
                5,
                new BigDecimal("100"),
                1,
                false,
                List.of());

        assertThrows(IllegalArgumentException.class, () -> inventoryService.initializeInventory(event));

        verify(inventoryItemRepository, never()).saveAndFlush(any());
    }

    @Test
    void productUpdateAppliesPriceSnapshotToEachVariant() {
        ProductUpdatedEvent event = new ProductUpdatedEvent(
                "product-1",
                new BigDecimal("100"),
                true,
                3,
                List.of(new ProductVariantSnapshot("variant-s", new BigDecimal("120"))));
        when(inventoryItemRepository.applyVariantSnapshot(
                "variant-s", new BigDecimal("120"), true, 3)).thenReturn(1);

        inventoryService.updateInfoSnapshotProduct(event);

        verify(inventoryItemRepository).applyVariantSnapshot(
                "variant-s", new BigDecimal("120"), true, 3);
    }

    @Test
    void productUpdateCreatesInventoryForNewVariant() {
        ProductUpdatedEvent event = new ProductUpdatedEvent(
                "product-1",
                new BigDecimal("100"),
                true,
                3,
                List.of(new ProductVariantSnapshot("variant-new", new BigDecimal("120"))),
                "shop-1");

        inventoryService.updateInfoSnapshotProduct(event);

        ArgumentCaptor<InventoryItem> itemCaptor = ArgumentCaptor.forClass(InventoryItem.class);
        verify(inventoryItemRepository).saveAndFlush(itemCaptor.capture());
        assertEquals("product-1", itemCaptor.getValue().getProductId());
        assertEquals("variant-new", itemCaptor.getValue().getVariantId());
        assertEquals("shop-1", itemCaptor.getValue().getShopId());
        assertEquals(0, itemCaptor.getValue().getQuantityOnHand());
        assertEquals(new BigDecimal("120"), itemCaptor.getValue().getPrice());
    }

    @Test
    void sellerInventoryReturnsWeightedAverageAndLatestBatchUnitCost() {
        InventoryItem item = new InventoryItem();
        item.setProductId("product-1");
        item.setVariantId("variant-1");
        item.setShopId("shop-1");
        item.setQuantityOnHand(5);
        item.setQuantityReserved(0);
        item.setCreatedAt(LocalDateTime.of(2026, 10, 1, 9, 0));
        when(shopClient.findShopIdByKeycloakUserId("seller-user"))
                .thenReturn(BaseResponse.ofSuccess("shop-1", "ok"));
        when(inventoryItemRepository.findByShopIdAndDeletedFalseOrderByUpdatedAtDesc("shop-1"))
                .thenReturn(List.of(item));

        StockBatchSummaryProjection summary = mock(StockBatchSummaryProjection.class);
        when(summary.getVariantId()).thenReturn("variant-1");
        when(summary.getInventoryCost()).thenReturn(new BigDecimal("500"));
        when(summary.getQuantityRemaining()).thenReturn(5L);
        when(summary.getUnpricedQuantityRemaining()).thenReturn(0L);
        when(summary.getLatestReceivedAt()).thenReturn(LocalDateTime.of(2026, 12, 18, 10, 30));
        when(summary.getFirstReceivedAt()).thenReturn(LocalDateTime.of(2026, 10, 1, 9, 0));
        when(stockBatchRepository.summarizeByVariantIds(List.of("variant-1")))
                .thenReturn(List.of(summary));
        when(lastSoldAtProvider.getLastSoldAt("variant-1", item.getCreatedAt()))
                .thenReturn(LocalDateTime.of(2026, 12, 10, 12, 0));

        StockBatch latestBatch = batch("variant-1", 3, new BigDecimal("150"));
        latestBatch.setReceivedAt(LocalDateTime.of(2026, 12, 18, 10, 30));
        StockBatch previousBatch = batch("variant-1", 2, new BigDecimal("100"));
        previousBatch.setReceivedAt(LocalDateTime.of(2026, 12, 17, 9, 0));
        when(stockBatchRepository.findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtDescIdDesc(
                "shop-1", List.of("variant-1")))
                .thenReturn(List.of(latestBatch, previousBatch));

        List<InventoryItemResponse> response = inventoryService.getSellerInventory("seller-user");

        assertEquals(new BigDecimal("500"), response.get(0).inventoryCost());
        assertEquals(new BigDecimal("100.00"), response.get(0).averageUnitCost());
        assertEquals(new BigDecimal("150"), response.get(0).latestUnitCost());
        assertEquals(LocalDateTime.of(2026, 12, 18, 10, 30), response.get(0).latestReceivedAt());
        assertEquals(LocalDateTime.of(2026, 12, 10, 12, 0), response.get(0).lastSoldAt());
        assertEquals(LocalDateTime.of(2026, 10, 1, 9, 0), response.get(0).firstReceivedAt());
    }

    @Test
    void sellerInventoryPrefersPersistedLastSoldAtWhenRemainingBatchHasNoUnitCost() {
        InventoryItem item = new InventoryItem();
        item.setProductId("product-1");
        item.setVariantId("variant-1");
        item.setShopId("shop-1");
        item.setQuantityOnHand(5);
        item.setQuantityReserved(0);
        item.setCreatedAt(LocalDateTime.of(2026, 10, 1, 9, 0));
        item.setLastSoldAt(LocalDateTime.of(2026, 12, 12, 12, 0));
        when(shopClient.findShopIdByKeycloakUserId("seller-user"))
                .thenReturn(BaseResponse.ofSuccess("shop-1", "ok"));
        when(inventoryItemRepository.findByShopIdAndDeletedFalseOrderByUpdatedAtDesc("shop-1"))
                .thenReturn(List.of(item));

        StockBatchSummaryProjection summary = mock(StockBatchSummaryProjection.class);
        when(summary.getVariantId()).thenReturn("variant-1");
        when(summary.getInventoryCost()).thenReturn(new BigDecimal("300"));
        when(summary.getQuantityRemaining()).thenReturn(5L);
        when(summary.getUnpricedQuantityRemaining()).thenReturn(2L);
        when(stockBatchRepository.summarizeByVariantIds(List.of("variant-1")))
                .thenReturn(List.of(summary));
        when(stockBatchRepository.findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtDescIdDesc(
                "shop-1", List.of("variant-1")))
                .thenReturn(List.of());

        List<InventoryItemResponse> response = inventoryService.getSellerInventory("seller-user");

        assertNull(response.get(0).averageUnitCost());
        assertEquals(LocalDateTime.of(2026, 12, 12, 12, 0), response.get(0).lastSoldAt());
    }

    @Test
    void receiveStockUpdatesQuantityAndCreatesCostedBatchAndMovement() {
        InventoryItem item = new InventoryItem();
        item.setProductId("product-1");
        item.setVariantId("product-1");
        item.setShopId("shop-1");
        item.setQuantityOnHand(8);
        item.setQuantityReserved(2);
        when(shopClient.findShopIdByKeycloakUserId("seller-user"))
                .thenReturn(BaseResponse.ofSuccess("shop-1", "ok"));
        when(inventoryItemRepository.findByShopIdAndProductIdInAndDeletedFalse("shop-1", List.of("product-1")))
                .thenReturn(List.of(item));
        when(inventoryItemRepository.findForUpdateByVariantIdAndShopId("product-1", "shop-1"))
                .thenReturn(Optional.of(item));
        when(stockBatchRepository.save(any(StockBatch.class))).thenAnswer(invocation -> {
            StockBatch batch = invocation.getArgument(0);
            batch.setId("batch-1");
            return batch;
        });

        StockReceiptRequest request = new StockReceiptRequest();
        request.setProductId("product-1");
        request.setQuantity(5);
        request.setUnitCost(new BigDecimal("1250.50"));
        request.setReferenceCode("PO-123");

        inventoryService.receiveStock("seller-user", request);

        assertEquals(13, item.getQuantityOnHand());
        ArgumentCaptor<StockBatch> batchCaptor = ArgumentCaptor.forClass(StockBatch.class);
        verify(stockBatchRepository).save(batchCaptor.capture());
        assertEquals(5, batchCaptor.getValue().getQuantityRemaining());
        assertEquals(new BigDecimal("1250.50"), batchCaptor.getValue().getUnitCost());

        ArgumentCaptor<StockMovement> movementCaptor = ArgumentCaptor.forClass(StockMovement.class);
        verify(stockMovementRepository).save(movementCaptor.capture());
        assertEquals("RECEIPT", movementCaptor.getValue().getMovementType());
        assertEquals("batch-1", movementCaptor.getValue().getBatchId());
        assertEquals(5, movementCaptor.getValue().getQuantityDelta());
    }

    @Test
    void receiveStockRejectsProductOutsideSellerShop() {
        when(shopClient.findShopIdByKeycloakUserId("seller-user"))
                .thenReturn(BaseResponse.ofSuccess("shop-1", "ok"));
        when(inventoryItemRepository.findByShopIdAndProductIdInAndDeletedFalse("shop-1", List.of("other-product")))
                .thenReturn(List.of());

        StockReceiptRequest request = new StockReceiptRequest();
        request.setProductId("other-product");
        request.setQuantity(1);
        request.setUnitCost(BigDecimal.ONE);

        assertThrows(BusinessException.class, () -> inventoryService.receiveStock("seller-user", request));
    }

    @Test
    void sellerMovementsReturnsRequestedServerPage() {
        when(shopClient.findShopIdByKeycloakUserId("seller-user"))
                .thenReturn(BaseResponse.ofSuccess("shop-1", "ok"));
        StockMovement movement = new StockMovement();
        movement.setId("movement-1");
        movement.setProductId("product-1");
        movement.setMovementType("RECEIPT");
        movement.setQuantityDelta(5);
        movement.setUnitCost(new BigDecimal("125"));
        movement.setCreatedAt(LocalDateTime.of(2026, 1, 15, 10, 0));
        PageRequest repositoryPage = PageRequest.of(1, 10);
        when(stockMovementRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(movement), repositoryPage, 11));

        Page<StockMovementResponse> response =
                inventoryService.getSellerMovements(
                        "seller-user",
                        "receipt",
                        LocalDate.of(2026, 1, 1),
                        LocalDate.of(2026, 1, 31),
                        List.of("product-1"),
                        2,
                        10);

        assertEquals(11, response.getTotalElements());
        assertEquals(2, response.getNumber() + 1);
        assertEquals("movement-1", response.getContent().get(0).id());
        assertEquals("RECEIPT", response.getContent().get(0).movementType());
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(stockMovementRepository).findAll(
                any(Specification.class), pageableCaptor.capture());
        assertEquals(1, pageableCaptor.getValue().getPageNumber());
        assertEquals(10, pageableCaptor.getValue().getPageSize());
    }

    @Test
    void sellerMovementsRejectsReversedDateRange() {
        assertThrows(
                BusinessException.class,
                () -> inventoryService.getSellerMovements(
                        "seller-user",
                        null,
                        LocalDate.of(2026, 1, 2),
                        LocalDate.of(2026, 1, 1),
                        null,
                        1,
                        10));
    }

    @Test
    void profitabilityUsesWeightedAverageBatchCostAndSubtractsMonthlyFeeOnce() {
        InventoryItem item = new InventoryItem();
        item.setProductId("product-1");
        item.setVariantId("product-1");
        item.setShopId("shop-1");
        item.setPrice(new BigDecimal("200"));
        item.setQuantityOnHand(4);
        item.setCounted(true);
        when(shopClient.findShopIdByKeycloakUserId("seller-user"))
                .thenReturn(BaseResponse.ofSuccess("shop-1", "ok"));
        when(inventoryItemRepository.findAllByShopIdAndDeletedFalseOrderByUpdatedAtDescProductIdAsc(
                "shop-1", PageRequest.of(0, 250)))
                .thenReturn(new SliceImpl<>(List.of(item), PageRequest.of(0, 250), false));
        when(salesQuantityProvider.getQuantitySold("product-1", REPORT_MONTH)).thenReturn(3);
        when(stockBatchRepository.findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtAscIdAsc(
                "shop-1", List.of("product-1")))
                .thenReturn(List.of(
                        batch("product-1", 2, new BigDecimal("100")),
                        batch("product-1", 2, new BigDecimal("150"))
                ));
        ReflectionTestUtils.setField(inventoryService, "monthlyPlatformFee", new BigDecimal("50"));

        SellerProfitabilityResponse report = inventoryService.getSellerProfitability("seller-user", REPORT_MONTH);

        assertEquals("2026-01", report.reportingPeriod());
        assertEquals(new BigDecimal("600"), report.salesRevenue());
        assertEquals(new BigDecimal("375.00"), report.costOfGoodsSold());
        assertEquals(new BigDecimal("225.00"), report.grossProfit());
        assertEquals(new BigDecimal("175.00"), report.netProfit());
    }

    @Test
    void profitabilityDoesNotReportNetProfitWhenWeightedAverageCostIsUnknown() {
        InventoryItem item = new InventoryItem();
        item.setProductId("product-1");
        item.setVariantId("product-1");
        item.setShopId("shop-1");
        item.setPrice(new BigDecimal("200"));
        item.setQuantityOnHand(5);
        item.setCounted(true);
        when(shopClient.findShopIdByKeycloakUserId("seller-user"))
                .thenReturn(BaseResponse.ofSuccess("shop-1", "ok"));
        when(inventoryItemRepository.findAllByShopIdAndDeletedFalseOrderByUpdatedAtDescProductIdAsc(
                "shop-1", PageRequest.of(0, 250)))
                .thenReturn(new SliceImpl<>(List.of(item), PageRequest.of(0, 250), false));
        when(salesQuantityProvider.getQuantitySold("product-1", REPORT_MONTH)).thenReturn(1);
        when(stockBatchRepository.findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtAscIdAsc(
                "shop-1", List.of("product-1")))
                .thenReturn(List.of(batch("product-1", 5, null)));
        ReflectionTestUtils.setField(inventoryService, "monthlyPlatformFee", new BigDecimal("50"));

        SellerProfitabilityResponse report = inventoryService.getSellerProfitability("seller-user", REPORT_MONTH);

        assertFalse(report.costComplete());
        assertNull(report.grossProfit());
        assertNull(report.netProfit());
    }

    @Test
    void profitabilityDoesNotReportNetProfitWhenRemainingBatchQuantityDoesNotMatchInventory() {
        InventoryItem item = new InventoryItem();
        item.setProductId("product-1");
        item.setVariantId("product-1");
        item.setShopId("shop-1");
        item.setPrice(new BigDecimal("200"));
        item.setQuantityOnHand(6);
        item.setCounted(true);
        when(shopClient.findShopIdByKeycloakUserId("seller-user"))
                .thenReturn(BaseResponse.ofSuccess("shop-1", "ok"));
        when(inventoryItemRepository.findAllByShopIdAndDeletedFalseOrderByUpdatedAtDescProductIdAsc(
                "shop-1", PageRequest.of(0, 250)))
                .thenReturn(new SliceImpl<>(List.of(item), PageRequest.of(0, 250), false));
        when(salesQuantityProvider.getQuantitySold("product-1", REPORT_MONTH)).thenReturn(1);
        when(stockBatchRepository.findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtAscIdAsc(
                "shop-1", List.of("product-1")))
                .thenReturn(List.of(batch("product-1", 5, new BigDecimal("100"))));
        ReflectionTestUtils.setField(inventoryService, "monthlyPlatformFee", new BigDecimal("50"));

        SellerProfitabilityResponse report = inventoryService.getSellerProfitability("seller-user", REPORT_MONTH);

        assertFalse(report.costComplete());
        assertNull(report.costOfGoodsSold());
        assertNull(report.grossProfit());
        assertNull(report.netProfit());
    }

    @Test
    void profitabilitySummaryAggregatesAcrossInventoryChunks() {
        InventoryItem firstItem = profitabilityItem("product-1", "200");
        InventoryItem secondItem = profitabilityItem("product-2", "100");
        firstItem.setQuantityOnHand(4);
        secondItem.setQuantityOnHand(1);
        PageRequest firstPage = PageRequest.of(0, 250);
        PageRequest secondPage = PageRequest.of(1, 250);
        when(shopClient.findShopIdByKeycloakUserId("seller-user"))
                .thenReturn(BaseResponse.ofSuccess("shop-1", "ok"));
        when(inventoryItemRepository.findAllByShopIdAndDeletedFalseOrderByUpdatedAtDescProductIdAsc(
                "shop-1", firstPage))
                .thenReturn(new SliceImpl<>(List.of(firstItem), firstPage, true));
        when(inventoryItemRepository.findAllByShopIdAndDeletedFalseOrderByUpdatedAtDescProductIdAsc(
                "shop-1", secondPage))
                .thenReturn(new SliceImpl<>(List.of(secondItem), secondPage, false));
        when(stockBatchRepository.findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtAscIdAsc(
                "shop-1", List.of("product-1")))
                .thenReturn(List.of(
                        batch("product-1", 2, new BigDecimal("100")),
                        batch("product-1", 2, new BigDecimal("150"))));
        when(stockBatchRepository.findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtAscIdAsc(
                "shop-1", List.of("product-2")))
                .thenReturn(List.of(batch("product-2", 1, new BigDecimal("50"))));
        when(salesQuantityProvider.getQuantitySold("product-1", REPORT_MONTH)).thenReturn(3);
        when(salesQuantityProvider.getQuantitySold("product-2", REPORT_MONTH)).thenReturn(1);
        ReflectionTestUtils.setField(inventoryService, "monthlyPlatformFee", new BigDecimal("50"));

        SellerProfitabilityResponse report = inventoryService.getSellerProfitability("seller-user", REPORT_MONTH);

        assertEquals(new BigDecimal("700"), report.salesRevenue());
        assertEquals(new BigDecimal("425.00"), report.costOfGoodsSold());
        assertEquals(new BigDecimal("225.00"), report.netProfit());
    }

    @Test
    void productProfitabilityLoadsOnlyRequestedShopProductsAndTheirBatches() {
        InventoryItem item = new InventoryItem();
        item.setProductId("product-1");
        item.setVariantId("product-1");
        item.setShopId("shop-1");
        item.setPrice(new BigDecimal("200"));
        item.setQuantityOnHand(5);
        item.setCounted(true);
        when(shopClient.findShopIdByKeycloakUserId("seller-user"))
                .thenReturn(BaseResponse.ofSuccess("shop-1", "ok"));
        when(inventoryItemRepository.findByShopIdAndProductIdInAndDeletedFalse(
                "shop-1", List.of("product-1", "product-2")))
                .thenReturn(List.of(item));
        when(stockBatchRepository.findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtAscIdAsc(
                "shop-1", List.of("product-1")))
                .thenReturn(List.of(batch("product-1", 5, new BigDecimal("100"))));
        when(salesQuantityProvider.getQuantitySold("product-1", REPORT_MONTH)).thenReturn(2);

        List<com.example.inventory_service.dto.response.ProductProfitabilityResponse> rows =
                inventoryService.getSellerProductProfitability(
                        "seller-user", List.of("product-1", "product-2"), REPORT_MONTH);

        assertEquals(1, rows.size());
        assertEquals("product-1", rows.get(0).productId());
        assertEquals(new BigDecimal("400"), rows.get(0).salesRevenue());
        verify(stockBatchRepository).findByShopIdAndVariantIdInAndDeletedFalseOrderByReceivedAtAscIdAsc(
                "shop-1", List.of("product-1"));
    }

    private StockBatch batch(String productId, int quantity, BigDecimal unitCost) {
        StockBatch batch = new StockBatch();
        batch.setProductId(productId);
        batch.setVariantId(productId);
        batch.setQuantityReceived(quantity);
        batch.setQuantityRemaining(quantity);
        batch.setUnitCost(unitCost);
        return batch;
    }

    private InventoryItem profitabilityItem(String productId, String price) {
        InventoryItem item = new InventoryItem();
        item.setProductId(productId);
        item.setVariantId(productId);
        item.setShopId("shop-1");
        item.setPrice(new BigDecimal(price));
        item.setCounted(true);
        return item;
    }
}
