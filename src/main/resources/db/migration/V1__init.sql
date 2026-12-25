-- POS Version 2 (Phase 1) - Central Portal Database (Mamr_Pos_Portal_DB)
-- Initial Flyway schema matching docs/v2/planning/phase1/database-schema-design.md

-- ============================================================================
-- 1. Branch Registry & Sync Engine (Central Only)
-- ============================================================================

CREATE TABLE branches (
    id                  UUID PRIMARY KEY,
    code                VARCHAR(30) NOT NULL,
    name                VARCHAR(255) NOT NULL,
    address             VARCHAR(500),
    phone               VARCHAR(50),
    api_token_hash      VARCHAR(255) NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    last_sync_at        TIMESTAMPTZ,
    last_pulled_version BIGINT NOT NULL DEFAULT 0,
    app_version         VARCHAR(50),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_branches_code UNIQUE (code)
);

CREATE INDEX idx_branches_status ON branches (status);
CREATE INDEX idx_branches_last_sync_at ON branches (last_sync_at);

CREATE TABLE central_change_log (
    sync_version     BIGSERIAL PRIMARY KEY,
    entity_type      VARCHAR(50) NOT NULL,
    entity_id        UUID NOT NULL,
    operation        VARCHAR(20) NOT NULL,
    target_branch_id UUID REFERENCES branches (id),
    payload          JSONB NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_central_change_log_pull ON central_change_log (target_branch_id, sync_version);
CREATE INDEX idx_central_change_log_entity ON central_change_log (entity_type, entity_id);

CREATE TABLE sync_inbox (
    event_id    UUID PRIMARY KEY,
    branch_id   UUID NOT NULL REFERENCES branches (id),
    event_type  VARCHAR(60) NOT NULL,
    status      VARCHAR(20) NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_sync_inbox_branch_received ON sync_inbox (branch_id, received_at DESC);

-- ============================================================================
-- 2. Users (Shared)
-- ============================================================================

CREATE TABLE users (
    id            UUID PRIMARY KEY,
    username      VARCHAR(100) NOT NULL,
    email         VARCHAR(255),
    password_hash VARCHAR(255) NOT NULL,
    full_name     VARCHAR(150),
    phone         VARCHAR(30),
    role          VARCHAR(30) NOT NULL,
    enabled       BOOLEAN NOT NULL DEFAULT TRUE,
    locked        BOOLEAN NOT NULL DEFAULT FALSE,
    auth_version  INTEGER NOT NULL DEFAULT 1,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_users_username UNIQUE (username)
);

CREATE UNIQUE INDEX uq_users_email ON users (email) WHERE email IS NOT NULL;

-- ============================================================================
-- 3. Master Product Catalog & Hierarchy (Shared - Authoritative Source)
-- ============================================================================

CREATE TABLE product_categories (
    id         UUID PRIMARY KEY,
    name       VARCHAR(255) NOT NULL,
    code       VARCHAR(100),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_product_categories_name_active ON product_categories (name) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_product_categories_code_active ON product_categories (code) WHERE code IS NOT NULL AND deleted_at IS NULL;
CREATE INDEX idx_product_categories_name ON product_categories (name);

CREATE TABLE product_brands (
    id          UUID PRIMARY KEY,
    category_id UUID NOT NULL REFERENCES product_categories (id),
    name        VARCHAR(255) NOT NULL,
    code        VARCHAR(100) NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at  TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_product_brands_code_active ON product_brands (code) WHERE deleted_at IS NULL;
CREATE INDEX idx_product_brands_category_id ON product_brands (category_id);
CREATE INDEX idx_product_brands_name ON product_brands (name);

CREATE TABLE product_groups (
    id               UUID PRIMARY KEY,
    category_id      UUID REFERENCES product_categories (id),
    brand_id         UUID REFERENCES product_brands (id),
    name             VARCHAR(255) NOT NULL,
    code             VARCHAR(100) NOT NULL,
    is_price_unified BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at       TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_product_groups_code_active ON product_groups (code) WHERE deleted_at IS NULL;
CREATE INDEX idx_product_groups_category_id ON product_groups (category_id);
CREATE INDEX idx_product_groups_brand_id ON product_groups (brand_id);
CREATE INDEX idx_product_groups_name ON product_groups (name);

CREATE TABLE product_manufacturers (
    id         UUID PRIMARY KEY,
    name       VARCHAR(255) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_product_manufacturers_name_active ON product_manufacturers (name) WHERE deleted_at IS NULL;
CREATE INDEX idx_product_manufacturers_name ON product_manufacturers (name);

CREATE TABLE product_suppliers (
    id         UUID PRIMARY KEY,
    name       VARCHAR(255) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_product_suppliers_name_active ON product_suppliers (name) WHERE deleted_at IS NULL;
CREATE INDEX idx_product_suppliers_name ON product_suppliers (name);

CREATE TABLE products (
    id                         UUID PRIMARY KEY,
    code                       VARCHAR(100),
    name                       VARCHAR(500) NOT NULL,
    type                       VARCHAR(20) NOT NULL DEFAULT 'INVENTORY',
    status                     VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    category_id                UUID REFERENCES product_categories (id),
    product_group_id           UUID REFERENCES product_groups (id),
    manufacturer_id            UUID REFERENCES product_manufacturers (id),
    base_selling_price         DECIMAL(19, 2) NOT NULL DEFAULT 0.00,
    expected_markup_percentage DECIMAL(10, 2),
    min_stock_level            DECIMAL(19, 3),
    max_stock_level            DECIMAL(19, 3),
    image_url                  VARCHAR(1000),
    catalog_revision           BIGINT NOT NULL DEFAULT 1,
    created_at                 TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                 TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at                 TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_products_code_active ON products (code) WHERE code IS NOT NULL AND deleted_at IS NULL;
CREATE INDEX idx_products_name ON products (name);
CREATE INDEX idx_products_status ON products (status);
CREATE INDEX idx_products_category_id ON products (category_id);
CREATE INDEX idx_products_group_id ON products (product_group_id);
CREATE INDEX idx_products_manufacturer_id ON products (manufacturer_id);
CREATE INDEX idx_products_updated_at ON products (updated_at);

CREATE TABLE product_barcodes (
    id         UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES products (id),
    barcode    VARCHAR(100) NOT NULL,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_product_barcodes_barcode_active ON product_barcodes (barcode) WHERE deleted_at IS NULL;
CREATE INDEX idx_product_barcodes_product_id ON product_barcodes (product_id);
CREATE INDEX idx_product_barcodes_barcode ON product_barcodes (barcode);

CREATE TABLE product_conversions (
    id                UUID PRIMARY KEY,
    parent_product_id UUID NOT NULL REFERENCES products (id),
    child_product_id  UUID NOT NULL REFERENCES products (id),
    parent_quantity   INTEGER NOT NULL,
    child_quantity    INTEGER NOT NULL,
    is_default        BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT chk_product_conversions_parent_qty CHECK (parent_quantity > 0),
    CONSTRAINT chk_product_conversions_child_qty CHECK (child_quantity > 0)
);

CREATE INDEX idx_product_conversions_parent_id ON product_conversions (parent_product_id);
CREATE INDEX idx_product_conversions_child_id ON product_conversions (child_product_id);

CREATE TABLE product_materials (
    id                  UUID PRIMARY KEY,
    product_id          UUID NOT NULL REFERENCES products (id),
    material_product_id UUID NOT NULL REFERENCES products (id),
    quantity            DECIMAL(19, 3) NOT NULL,
    CONSTRAINT chk_product_materials_qty CHECK (quantity > 0)
);

CREATE INDEX idx_product_materials_product_id ON product_materials (product_id);
CREATE INDEX idx_product_materials_material_id ON product_materials (material_product_id);

CREATE TABLE product_supplier_links (
    product_id  UUID NOT NULL REFERENCES products (id),
    supplier_id UUID NOT NULL REFERENCES product_suppliers (id),
    PRIMARY KEY (product_id, supplier_id)
);

CREATE INDEX idx_product_supplier_links_supplier_id ON product_supplier_links (supplier_id);

-- ============================================================================
-- 4. Multi-Branch Pricing Matrix (Shared - All Branches)
-- ============================================================================

CREATE TABLE branch_product_prices (
    id            UUID PRIMARY KEY,
    branch_id     UUID NOT NULL REFERENCES branches (id),
    product_id    UUID NOT NULL REFERENCES products (id),
    selling_price DECIMAL(19, 2) NOT NULL,
    price_version BIGINT NOT NULL DEFAULT 1,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_branch_product_prices_branch_product UNIQUE (branch_id, product_id)
);

CREATE INDEX idx_branch_product_prices_product_id ON branch_product_prices (product_id);
