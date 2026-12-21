-- Run against inventory_service after taking a backup.
-- This version matches the supplied DDL: inventory_items.variant_id already exists.
-- Existing product-level rows and reservations are mapped to their default variant,
-- whose ID is the same as product_id.

UPDATE inventory_items
SET variant_id = product_id
WHERE variant_id IS NULL;

ALTER TABLE inventory_stock_batches
    ADD COLUMN variant_id VARCHAR(36) NULL AFTER product_id;

UPDATE inventory_stock_batches
SET variant_id = product_id
WHERE variant_id IS NULL;

ALTER TABLE inventory_stock_batches
    MODIFY COLUMN variant_id VARCHAR(36) NOT NULL,
    ADD KEY idx_inventory_batch_variant_remaining (variant_id, quantity_remaining);

ALTER TABLE inventory_stock_movements
    ADD COLUMN variant_id VARCHAR(36) NULL AFTER product_id;

UPDATE inventory_stock_movements
SET variant_id = product_id
WHERE variant_id IS NULL;

ALTER TABLE inventory_stock_movements
    MODIFY COLUMN variant_id VARCHAR(36) NOT NULL,
    ADD KEY idx_inventory_movement_variant_created (variant_id, created_at);

ALTER TABLE stock_reservations
    ADD COLUMN variant_id VARCHAR(36) NULL AFTER product_id;

UPDATE stock_reservations
SET variant_id = product_id
WHERE variant_id IS NULL;

-- Remove the old product-level reference before dropping its unique index.
ALTER TABLE stock_reservations
    DROP FOREIGN KEY fk_res_item,
    DROP INDEX uk_res_order_product;

ALTER TABLE inventory_items
    DROP INDEX uk_inv_product,
    MODIFY COLUMN variant_id VARCHAR(36) NOT NULL,
    ADD UNIQUE KEY uk_inv_variant_id (variant_id);

ALTER TABLE stock_reservations
    MODIFY COLUMN variant_id VARCHAR(36) NOT NULL,
    ADD UNIQUE KEY uk_res_order_variant (order_id, variant_id),
    ADD CONSTRAINT fk_res_variant
        FOREIGN KEY (variant_id) REFERENCES inventory_items (variant_id);

-- Check that all legacy rows were mapped and the new stock key is unique.
SELECT
    (SELECT COUNT(*) FROM inventory_items WHERE variant_id IS NULL) AS items_without_variant,
    (SELECT COUNT(*) FROM inventory_stock_batches WHERE variant_id IS NULL) AS batches_without_variant,
    (SELECT COUNT(*) FROM inventory_stock_movements WHERE variant_id IS NULL) AS movements_without_variant,
    (SELECT COUNT(*) FROM stock_reservations WHERE variant_id IS NULL) AS reservations_without_variant;
