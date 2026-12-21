-- DEVELOPMENT ONLY. Back up inventory_service before running.
-- Adds cost/date history for the existing Size=L quantity without changing inventory_items.
-- Edit the values below if the quantity, unit cost, or received date differs.

SET @product_id = 'f170f082-7e0c-458d-8130-dc354b7eb496';
SET @variant_id = '0fec820c-fc2e-11f1-9dd9-c035323cc276';
SET @expected_quantity = 10;
SET @unit_cost = 199000.00;
SET @received_at = '2026-12-21 12:00:00';
SET @reference_code = 'MANUAL-OPENING-STOCK';
SET @note = 'Bổ sung giá vốn và ngày nhận cho tồn hiện có; không cộng thêm số lượng.';
SET @batch_id = UUID();
SET @movement_id = UUID();

START TRANSACTION;

SELECT COUNT(*) = 1
INTO @safe_to_record
FROM catalog_service.products p
JOIN catalog_service.product_variants v
    ON v.product_id = p.id
   AND v.id = @variant_id
   AND v.active = 1
   AND v.deleted = 0
   AND JSON_LENGTH(v.option_values) = 1
   AND JSON_UNQUOTE(JSON_EXTRACT(v.option_values, '$.Size')) = 'L'
JOIN inventory_service.inventory_items i
    ON i.product_id = p.id
   AND i.variant_id = v.id
   AND i.quantity_on_hand = @expected_quantity
   AND i.quantity_reserved = 0
WHERE p.id = @product_id
  AND p.deleted = 0
  AND NOT EXISTS (
      SELECT 1
      FROM inventory_service.inventory_stock_batches b
      WHERE b.variant_id = @variant_id
  );

SELECT @safe_to_record AS safe_to_record;

INSERT INTO inventory_service.inventory_stock_batches (
    id,
    product_id,
    variant_id,
    shop_id,
    quantity_received,
    quantity_remaining,
    unit_cost,
    received_at,
    reference_code,
    note,
    created_at,
    created_by
)
SELECT
    @batch_id,
    i.product_id,
    i.variant_id,
    i.shop_id,
    i.quantity_on_hand,
    i.quantity_on_hand,
    @unit_cost,
    @received_at,
    @reference_code,
    @note,
    NOW(),
    'MANUAL-SQL'
FROM inventory_service.inventory_items i
WHERE i.product_id = @product_id
  AND i.variant_id = @variant_id
  AND i.quantity_on_hand = @expected_quantity
  AND i.quantity_reserved = 0
  AND @safe_to_record = 1;

INSERT INTO inventory_service.inventory_stock_movements (
    id,
    product_id,
    variant_id,
    shop_id,
    batch_id,
    movement_type,
    quantity_delta,
    unit_cost,
    reference_code,
    note,
    created_at,
    created_by
)
SELECT
    @movement_id,
    b.product_id,
    b.variant_id,
    b.shop_id,
    b.id,
    'OPENING_BALANCE',
    b.quantity_received,
    b.unit_cost,
    b.reference_code,
    b.note,
    NOW(),
    'MANUAL-SQL'
FROM inventory_service.inventory_stock_batches b
WHERE b.id = @batch_id
  AND @safe_to_record = 1;

COMMIT;

-- safe_to_record must be 1. quantity_on_hand remains unchanged.
SELECT
    i.product_id,
    i.variant_id,
    i.quantity_on_hand,
    i.quantity_reserved,
    i.available,
    b.quantity_received,
    b.quantity_remaining,
    b.unit_cost,
    b.received_at,
    b.reference_code
FROM inventory_service.inventory_items i
LEFT JOIN inventory_service.inventory_stock_batches b
    ON b.variant_id = i.variant_id
WHERE i.product_id = @product_id
  AND i.variant_id = @variant_id;
