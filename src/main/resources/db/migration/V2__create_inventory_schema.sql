CREATE TABLE categories (
  id BIGSERIAL PRIMARY KEY,
  name VARCHAR(100) NOT NULL UNIQUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE locations (
  id BIGSERIAL PRIMARY KEY,
  code VARCHAR(30) NOT NULL UNIQUE,
  name VARCHAR(100) NOT NULL
);

CREATE TABLE products (
  id BIGSERIAL PRIMARY KEY,
  sku VARCHAR(60) NOT NULL UNIQUE,
  name VARCHAR(160) NOT NULL,
  category_id BIGINT REFERENCES categories(id),
  base_unit VARCHAR(10) NOT NULL CHECK (base_unit IN ('ML','G','PCS')),
  min_stock_base NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (min_stock_base >= 0),
  cost_per_base_unit_eur NUMERIC(14,6) NOT NULL DEFAULT 0 CHECK (cost_per_base_unit_eur >= 0),
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE packaging_units (
  id BIGSERIAL PRIMARY KEY,
  product_id BIGINT NOT NULL REFERENCES products(id) ON DELETE CASCADE,
  code VARCHAR(40) NOT NULL,
  label VARCHAR(80) NOT NULL,
  factor_to_base NUMERIC(14,3) NOT NULL CHECK (factor_to_base > 0),
  UNIQUE(product_id, code)
);

CREATE TABLE recipes (
  id BIGSERIAL PRIMARY KEY,
  sale_product_id BIGINT NOT NULL UNIQUE REFERENCES products(id) ON DELETE CASCADE
);

CREATE TABLE recipe_items (
  id BIGSERIAL PRIMARY KEY,
  recipe_id BIGINT NOT NULL REFERENCES recipes(id) ON DELETE CASCADE,
  ingredient_product_id BIGINT NOT NULL REFERENCES products(id),
  quantity_base NUMERIC(14,3) NOT NULL CHECK (quantity_base > 0),
  UNIQUE(recipe_id, ingredient_product_id)
);

CREATE TABLE stock_batches (
  id BIGSERIAL PRIMARY KEY,
  product_id BIGINT NOT NULL REFERENCES products(id),
  location_id BIGINT NOT NULL REFERENCES locations(id),
  received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  expiry_date DATE,
  remaining_base NUMERIC(14,3) NOT NULL CHECK (remaining_base >= 0),
  source_reference VARCHAR(120)
);

CREATE TABLE stock_movements (
  id BIGSERIAL PRIMARY KEY,
  product_id BIGINT NOT NULL REFERENCES products(id),
  location_id BIGINT NOT NULL REFERENCES locations(id),
  batch_id BIGINT REFERENCES stock_batches(id),
  movement_type VARCHAR(20) NOT NULL CHECK (movement_type IN ('RECEIPT','TRANSFER_IN','TRANSFER_OUT','SALE','COUNT_ADJUSTMENT')),
  quantity_base NUMERIC(14,3) NOT NULL CHECK (quantity_base > 0),
  reference_type VARCHAR(30),
  reference_id BIGINT,
  note TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE supplier_receipts (
  id BIGSERIAL PRIMARY KEY,
  invoice_number VARCHAR(100) NOT NULL,
  status VARCHAR(20) NOT NULL CHECK (status IN ('RECEIVED','PARTIAL')),
  location_id BIGINT NOT NULL REFERENCES locations(id),
  confirmed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE supplier_receipt_items (
  id BIGSERIAL PRIMARY KEY,
  receipt_id BIGINT NOT NULL REFERENCES supplier_receipts(id) ON DELETE CASCADE,
  product_id BIGINT NOT NULL REFERENCES products(id),
  packaging_unit_id BIGINT REFERENCES packaging_units(id),
  expected_quantity NUMERIC(14,3) NOT NULL CHECK (expected_quantity >= 0),
  received_quantity NUMERIC(14,3) NOT NULL CHECK (received_quantity >= 0),
  received_base NUMERIC(14,3) NOT NULL CHECK (received_base >= 0),
  unit_cost_eur NUMERIC(14,6) NOT NULL CHECK (unit_cost_eur >= 0),
  expiry_date DATE,
  CHECK (received_quantity <= expected_quantity)
);

CREATE TABLE stock_transfers (
  id BIGSERIAL PRIMARY KEY,
  source_location_id BIGINT NOT NULL REFERENCES locations(id),
  destination_location_id BIGINT NOT NULL REFERENCES locations(id),
  status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (source_location_id <> destination_location_id)
);

CREATE TABLE stock_transfer_items (
  id BIGSERIAL PRIMARY KEY,
  transfer_id BIGINT NOT NULL REFERENCES stock_transfers(id) ON DELETE CASCADE,
  product_id BIGINT NOT NULL REFERENCES products(id),
  quantity_base NUMERIC(14,3) NOT NULL CHECK (quantity_base > 0)
);

CREATE TABLE inventory_counts (
  id BIGSERIAL PRIMARY KEY,
  location_id BIGINT NOT NULL REFERENCES locations(id),
  status VARCHAR(20) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','COMPLETED')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  completed_at TIMESTAMPTZ
);

CREATE TABLE inventory_count_items (
  id BIGSERIAL PRIMARY KEY,
  count_id BIGINT NOT NULL REFERENCES inventory_counts(id) ON DELETE CASCADE,
  product_id BIGINT NOT NULL REFERENCES products(id),
  expected_base NUMERIC(14,3) NOT NULL,
  counted_base NUMERIC(14,3),
  difference_base NUMERIC(14,3),
  UNIQUE(count_id, product_id)
);

CREATE TABLE sales (
  id BIGSERIAL PRIMARY KEY,
  sale_product_id BIGINT NOT NULL REFERENCES products(id),
  quantity INTEGER NOT NULL CHECK (quantity > 0),
  location_id BIGINT NOT NULL REFERENCES locations(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_stock_batches_product_location_expiry ON stock_batches(product_id, location_id, expiry_date);
CREATE INDEX idx_stock_movements_product_created ON stock_movements(product_id, created_at DESC);

INSERT INTO locations(code, name) VALUES ('WAREHOUSE', 'Depo'), ('BAR', 'Bar');
INSERT INTO categories(name) VALUES ('İçecek'), ('Gıda'), ('Atıştırmalık'), ('Sarf Malzeme');
