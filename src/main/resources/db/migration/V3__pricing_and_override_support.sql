ALTER TABLE products
    ADD COLUMN base_buying_price DECIMAL(19, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE products
    ADD CONSTRAINT chk_products_base_buying_price CHECK (base_buying_price >= 0);

ALTER TABLE branch_product_prices
    ADD COLUMN expected_markup_percentage DECIMAL(10, 2),
    ADD COLUMN deleted_at TIMESTAMPTZ;

CREATE INDEX idx_branch_product_prices_active
    ON branch_product_prices (branch_id, product_id)
    WHERE deleted_at IS NULL;
