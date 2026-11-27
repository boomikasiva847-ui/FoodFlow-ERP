-- FoodFlow ERP schema. Stock is derived from signed stock_movements.quantity_delta.
CREATE TABLE IF NOT EXISTS customers (
 id BIGSERIAL PRIMARY KEY, code VARCHAR(30) UNIQUE, name VARCHAR(160) NOT NULL, type VARCHAR(30) NOT NULL DEFAULT 'RETAILER',
 state VARCHAR(80) NOT NULL DEFAULT 'Tamil Nadu', state_code VARCHAR(2) NOT NULL DEFAULT '33', gstin VARCHAR(15), phone VARCHAR(30), email VARCHAR(150),
 address TEXT, credit_days INT NOT NULL DEFAULT 15, active BOOLEAN NOT NULL DEFAULT TRUE, created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS suppliers (
 id BIGSERIAL PRIMARY KEY, code VARCHAR(30) UNIQUE, name VARCHAR(160) NOT NULL, state VARCHAR(80), state_code VARCHAR(2), gstin VARCHAR(15),
 phone VARCHAR(30), email VARCHAR(150), address TEXT, active BOOLEAN NOT NULL DEFAULT TRUE, created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS items (
 id BIGSERIAL PRIMARY KEY, sku VARCHAR(50) UNIQUE, name VARCHAR(160) NOT NULL, category VARCHAR(30) NOT NULL CHECK(category IN ('RAW','PACKAGING','FINISHED')),
 unit VARCHAR(20) NOT NULL, hsn VARCHAR(20), gst_rate NUMERIC(5,2) NOT NULL DEFAULT 5, avg_cost NUMERIC(16,4) NOT NULL DEFAULT 0,
 selling_price NUMERIC(16,2) NOT NULL DEFAULT 0, reorder_level NUMERIC(16,3) NOT NULL DEFAULT 0, active BOOLEAN NOT NULL DEFAULT TRUE,
 created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS item_batches (
 id BIGSERIAL PRIMARY KEY, item_id BIGINT NOT NULL REFERENCES items(id), batch_no VARCHAR(80) NOT NULL, expiry_date DATE,
 received_at TIMESTAMP NOT NULL DEFAULT NOW(), qty_received NUMERIC(16,3) NOT NULL, qty_remaining NUMERIC(16,3) NOT NULL,
 unit_cost NUMERIC(16,4) NOT NULL DEFAULT 0, source_type VARCHAR(30), source_id BIGINT, UNIQUE(item_id,batch_no)
);
CREATE TABLE IF NOT EXISTS stock_movements (
 id BIGSERIAL PRIMARY KEY, item_id BIGINT NOT NULL REFERENCES items(id), batch_id BIGINT REFERENCES item_batches(id), movement_type VARCHAR(40) NOT NULL,
 quantity_delta NUMERIC(16,3) NOT NULL, unit_cost NUMERIC(16,4) NOT NULL DEFAULT 0, source_type VARCHAR(40) NOT NULL,
 source_id BIGINT, reference VARCHAR(100), notes TEXT, created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_stock_item_date ON stock_movements(item_id,created_at);
CREATE INDEX IF NOT EXISTS ix_batch_fefo ON item_batches(item_id,expiry_date,received_at);
CREATE OR REPLACE VIEW stock_balances AS
 SELECT i.id item_id, i.sku, i.name, i.category, i.unit, i.reorder_level, i.avg_cost, i.selling_price,
        COALESCE(SUM(sm.quantity_delta),0)::NUMERIC(16,3) AS quantity,
        COALESCE((SELECT SUM(b.qty_remaining) FROM item_batches b WHERE b.item_id=i.id AND (b.expiry_date IS NULL OR b.expiry_date>=CURRENT_DATE)),0)::NUMERIC(16,3) AS available_quantity,
        COALESCE((SELECT SUM(b.qty_remaining) FROM item_batches b WHERE b.item_id=i.id AND b.expiry_date<CURRENT_DATE),0)::NUMERIC(16,3) AS expired_quantity
 FROM items i LEFT JOIN stock_movements sm ON sm.item_id=i.id GROUP BY i.id;

CREATE TABLE IF NOT EXISTS customer_prices (
 id BIGSERIAL PRIMARY KEY, customer_id BIGINT NOT NULL REFERENCES customers(id), item_id BIGINT NOT NULL REFERENCES items(id),
 unit_price NUMERIC(16,2) NOT NULL CHECK(unit_price>=0), scheme_note TEXT, UNIQUE(customer_id,item_id)
);
CREATE TABLE IF NOT EXISTS bom_headers (
 id BIGSERIAL PRIMARY KEY, product_item_id BIGINT NOT NULL REFERENCES items(id), version_no INT NOT NULL, batch_yield NUMERIC(16,3) NOT NULL,
 tolerance_percent NUMERIC(7,3) NOT NULL DEFAULT 3, active BOOLEAN NOT NULL DEFAULT TRUE, notes TEXT, created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW(),
 UNIQUE(product_item_id,version_no)
);
CREATE TABLE IF NOT EXISTS bom_lines (
 id BIGSERIAL PRIMARY KEY, bom_id BIGINT NOT NULL REFERENCES bom_headers(id) ON DELETE CASCADE, material_item_id BIGINT NOT NULL REFERENCES items(id),
 quantity NUMERIC(16,4) NOT NULL CHECK(quantity>0), unit VARCHAR(20) NOT NULL, UNIQUE(bom_id,material_item_id)
);
CREATE TABLE IF NOT EXISTS purchase_headers (
 id BIGSERIAL PRIMARY KEY, purchase_no VARCHAR(50) UNIQUE, supplier_id BIGINT NOT NULL REFERENCES suppliers(id), supplier_invoice_no VARCHAR(80),
 purchase_date DATE NOT NULL DEFAULT CURRENT_DATE, status VARCHAR(20) NOT NULL DEFAULT 'POSTED', taxable NUMERIC(16,2) NOT NULL DEFAULT 0,
 gst NUMERIC(16,2) NOT NULL DEFAULT 0, total NUMERIC(16,2) NOT NULL DEFAULT 0, notes TEXT, created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS purchase_lines (
 id BIGSERIAL PRIMARY KEY, purchase_id BIGINT NOT NULL REFERENCES purchase_headers(id) ON DELETE CASCADE, item_id BIGINT NOT NULL REFERENCES items(id),
 quantity NUMERIC(16,3) NOT NULL, unit VARCHAR(20) NOT NULL, rate NUMERIC(16,4) NOT NULL, gst_rate NUMERIC(5,2) NOT NULL DEFAULT 0,
 taxable NUMERIC(16,2) NOT NULL, gst NUMERIC(16,2) NOT NULL, batch_no VARCHAR(80), expiry_date DATE
);
CREATE TABLE IF NOT EXISTS supplier_payments (
 id BIGSERIAL PRIMARY KEY, supplier_id BIGINT NOT NULL REFERENCES suppliers(id), purchase_id BIGINT REFERENCES purchase_headers(id),
 amount NUMERIC(16,2) NOT NULL CHECK(amount>0), reference VARCHAR(100), notes TEXT, payment_date DATE NOT NULL DEFAULT CURRENT_DATE, created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS production_runs (
 id BIGSERIAL PRIMARY KEY, run_no VARCHAR(50) UNIQUE, bom_id BIGINT NOT NULL REFERENCES bom_headers(id), product_item_id BIGINT NOT NULL REFERENCES items(id),
 planned_output NUMERIC(16,3) NOT NULL, actual_good NUMERIC(16,3) NOT NULL, scrap_qty NUMERIC(16,3) NOT NULL DEFAULT 0,
 labour_cost NUMERIC(16,2) NOT NULL DEFAULT 0, power_cost NUMERIC(16,2) NOT NULL DEFAULT 0, gas_cost NUMERIC(16,2) NOT NULL DEFAULT 0,
 other_overhead NUMERIC(16,2) NOT NULL DEFAULT 0, material_cost NUMERIC(16,2) NOT NULL DEFAULT 0, total_cost NUMERIC(16,2) NOT NULL DEFAULT 0,
 unit_cost NUMERIC(16,4) NOT NULL DEFAULT 0, yield_variance NUMERIC(9,3) NOT NULL DEFAULT 0, batch_no VARCHAR(80), expiry_date DATE,
 notes TEXT, created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS production_consumptions (
 id BIGSERIAL PRIMARY KEY, run_id BIGINT NOT NULL REFERENCES production_runs(id) ON DELETE CASCADE, item_id BIGINT NOT NULL REFERENCES items(id),
 planned_qty NUMERIC(16,3) NOT NULL, actual_qty NUMERIC(16,3) NOT NULL, variance_qty NUMERIC(16,3) NOT NULL,
 variance_percent NUMERIC(9,3) NOT NULL, unit_cost NUMERIC(16,4) NOT NULL, line_cost NUMERIC(16,2) NOT NULL
);
CREATE TABLE IF NOT EXISTS production_plans (
 id BIGSERIAL PRIMARY KEY, product_item_id BIGINT NOT NULL REFERENCES items(id), planned_batches INT NOT NULL, required_qty NUMERIC(16,3) NOT NULL,
 status VARCHAR(20) NOT NULL DEFAULT 'OPEN', planned_date DATE NOT NULL DEFAULT CURRENT_DATE, notes TEXT, created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS sales_orders (
 id BIGSERIAL PRIMARY KEY, order_no VARCHAR(50) UNIQUE, customer_id BIGINT NOT NULL REFERENCES customers(id), salesman_username VARCHAR(100) NOT NULL,
 status VARCHAR(30) NOT NULL DEFAULT 'SUBMITTED', order_date DATE NOT NULL DEFAULT CURRENT_DATE, required_date DATE, notes TEXT, idempotency_key VARCHAR(80) UNIQUE,
 approved_by VARCHAR(100), approved_at TIMESTAMP, rejected_reason TEXT, created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
ALTER TABLE sales_orders ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(80);
CREATE UNIQUE INDEX IF NOT EXISTS ux_sales_order_idempotency ON sales_orders(idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE TABLE IF NOT EXISTS order_lines (
 id BIGSERIAL PRIMARY KEY, order_id BIGINT NOT NULL REFERENCES sales_orders(id) ON DELETE CASCADE, item_id BIGINT NOT NULL REFERENCES items(id),
 quantity NUMERIC(16,3) NOT NULL CHECK(quantity>0), unit_price NUMERIC(16,2) NOT NULL CHECK(unit_price>=0), discount_percent NUMERIC(6,3) NOT NULL DEFAULT 0,
 UNIQUE(order_id,item_id)
);
CREATE TABLE IF NOT EXISTS invoices (
 id BIGSERIAL PRIMARY KEY, invoice_no VARCHAR(60) UNIQUE, order_id BIGINT NOT NULL UNIQUE REFERENCES sales_orders(id), invoice_date DATE NOT NULL DEFAULT CURRENT_DATE,
 financial_year VARCHAR(10) NOT NULL, seller_name VARCHAR(160) NOT NULL, seller_gstin VARCHAR(15), seller_address TEXT,
 recipient_gstin VARCHAR(15), place_of_supply VARCHAR(80) NOT NULL, place_state_code VARCHAR(2), reverse_charge BOOLEAN NOT NULL DEFAULT FALSE,
 taxable NUMERIC(16,2) NOT NULL, cgst NUMERIC(16,2) NOT NULL DEFAULT 0, sgst NUMERIC(16,2) NOT NULL DEFAULT 0,
 igst NUMERIC(16,2) NOT NULL DEFAULT 0, total_tax NUMERIC(16,2) NOT NULL, total NUMERIC(16,2) NOT NULL,
 status VARCHAR(20) NOT NULL DEFAULT 'POSTED', created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS invoice_lines (
 id BIGSERIAL PRIMARY KEY, invoice_id BIGINT NOT NULL REFERENCES invoices(id) ON DELETE CASCADE, item_id BIGINT NOT NULL REFERENCES items(id),
 description VARCHAR(180) NOT NULL, hsn VARCHAR(20), quantity NUMERIC(16,3) NOT NULL, rate NUMERIC(16,2) NOT NULL,
 discount NUMERIC(16,2) NOT NULL DEFAULT 0, taxable NUMERIC(16,2) NOT NULL, gst_rate NUMERIC(5,2) NOT NULL, cgst NUMERIC(16,2) NOT NULL DEFAULT 0,
 sgst NUMERIC(16,2) NOT NULL DEFAULT 0, igst NUMERIC(16,2) NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS dispatches (
 id BIGSERIAL PRIMARY KEY, dispatch_no VARCHAR(50) UNIQUE, order_id BIGINT NOT NULL REFERENCES sales_orders(id), invoice_id BIGINT NOT NULL REFERENCES invoices(id),
 dispatch_date DATE NOT NULL DEFAULT CURRENT_DATE, transporter VARCHAR(120), vehicle_no VARCHAR(40), delivery_note TEXT, created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS dispatch_lines (
 id BIGSERIAL PRIMARY KEY, dispatch_id BIGINT NOT NULL REFERENCES dispatches(id) ON DELETE CASCADE, item_id BIGINT NOT NULL REFERENCES items(id),
 batch_id BIGINT REFERENCES item_batches(id), quantity NUMERIC(16,3) NOT NULL
);
CREATE TABLE IF NOT EXISTS payment_receipts (
 id BIGSERIAL PRIMARY KEY, receipt_no VARCHAR(50) UNIQUE, customer_id BIGINT NOT NULL REFERENCES customers(id), amount NUMERIC(16,2) NOT NULL CHECK(amount>0),
 payment_mode VARCHAR(30) NOT NULL DEFAULT 'BANK', reference VARCHAR(100), payment_date DATE NOT NULL DEFAULT CURRENT_DATE, notes TEXT, created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS payment_allocations (
 id BIGSERIAL PRIMARY KEY, receipt_id BIGINT NOT NULL REFERENCES payment_receipts(id) ON DELETE CASCADE, invoice_id BIGINT NOT NULL REFERENCES invoices(id),
 amount NUMERIC(16,2) NOT NULL CHECK(amount>0), UNIQUE(receipt_id,invoice_id)
);
CREATE TABLE IF NOT EXISTS credit_notes (
 id BIGSERIAL PRIMARY KEY, credit_note_no VARCHAR(60) UNIQUE, invoice_id BIGINT NOT NULL REFERENCES invoices(id), reason TEXT NOT NULL,
 taxable NUMERIC(16,2) NOT NULL, cgst NUMERIC(16,2) NOT NULL, sgst NUMERIC(16,2) NOT NULL, igst NUMERIC(16,2) NOT NULL,
 total NUMERIC(16,2) NOT NULL, created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS sales_returns (
 id BIGSERIAL PRIMARY KEY, return_no VARCHAR(50) UNIQUE, invoice_id BIGINT NOT NULL REFERENCES invoices(id), item_id BIGINT NOT NULL REFERENCES items(id),
 quantity NUMERIC(16,3) NOT NULL, reason TEXT, batch_no VARCHAR(80), created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS audit_logs (
 id BIGSERIAL PRIMARY KEY, username VARCHAR(100) NOT NULL, action VARCHAR(60) NOT NULL, entity VARCHAR(60) NOT NULL, entity_id VARCHAR(80),
 before_data JSONB, after_data JSONB, ip_address VARCHAR(80), created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS visit_logs (
 id BIGSERIAL PRIMARY KEY, salesman_username VARCHAR(100) NOT NULL, customer_id BIGINT REFERENCES customers(id), visit_time TIMESTAMP NOT NULL DEFAULT NOW(),
 latitude NUMERIC(10,7), longitude NUMERIC(10,7), outcome VARCHAR(120), notes TEXT
);
CREATE TABLE IF NOT EXISTS app_users (
 id BIGSERIAL PRIMARY KEY,
 username VARCHAR(60) NOT NULL UNIQUE,
 password_hash VARCHAR(100) NOT NULL,
 full_name VARCHAR(160) NOT NULL,
 role VARCHAR(20) NOT NULL CHECK(role IN ('ADMIN','SALES','PRODUCTION','AUDITOR','OWNER')),
 active BOOLEAN NOT NULL DEFAULT TRUE,
 created_by VARCHAR(60),
 created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_app_users_role ON app_users(role,active);
CREATE UNIQUE INDEX IF NOT EXISTS ux_app_users_username_ci ON app_users(lower(username));
CREATE TABLE IF NOT EXISTS app_settings (setting_key VARCHAR(100) PRIMARY KEY, setting_value TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS invoice_sequences (financial_year VARCHAR(10) PRIMARY KEY, last_number INT NOT NULL CHECK(last_number>0));

-- Demo masters; all benchmark data are intentionally synthetic.
INSERT INTO customers(code,name,type,state,state_code,gstin,phone,address,credit_days) VALUES
 ('CUST-001','Retailer A','RETAILER','Tamil Nadu','33','33BBBBB0000B1Z5','9000000011','Chennai, Tamil Nadu',15),
 ('CUST-002','Distributor B','DISTRIBUTOR','Karnataka','29','29CCCCC0000C1Z5','9000000022','Bengaluru, Karnataka',30)
ON CONFLICT(code) DO NOTHING;
INSERT INTO suppliers(code,name,state,state_code,gstin,phone,address) VALUES
 ('SUP-001','Demo Flour & Ingredients Supplier','Tamil Nadu','33','33AAAAA0000A1Z5','9000000099','Chennai, Tamil Nadu')
ON CONFLICT(code) DO NOTHING;
INSERT INTO items(sku,name,category,unit,hsn,gst_rate,avg_cost,selling_price,reorder_level) VALUES
 ('RM-FLOUR','Flour','RAW','kg','1101',5,42,0,25),
 ('RM-OIL','Cooking Oil','RAW','L','1517',5,140,0,10),
 ('RM-SPICE','Salt & Spice Mix','RAW','kg','0910',5,200,0,2),
 ('PK-POUCH','200 g Pouch','PACKAGING','piece','3923',18,2.5,0,100),
 ('PK-CARTON','Carton (20 packets)','PACKAGING','piece','4819',18,15,0,5),
 ('FG-MURUKKU-200','Murukku 200 g','FINISHED','packet','21069099',5,0,50,40)
ON CONFLICT(sku) DO NOTHING;
INSERT INTO item_batches(item_id,batch_no,expiry_date,qty_received,qty_remaining,unit_cost,source_type)
 SELECT id,'OPENING-'||sku,NULL,CASE sku WHEN 'RM-FLOUR' THEN 100 WHEN 'RM-OIL' THEN 30 WHEN 'RM-SPICE' THEN 5 WHEN 'PK-POUCH' THEN 500 WHEN 'PK-CARTON' THEN 30 ELSE 50 END,
 CASE sku WHEN 'RM-FLOUR' THEN 100 WHEN 'RM-OIL' THEN 30 WHEN 'RM-SPICE' THEN 5 WHEN 'PK-POUCH' THEN 500 WHEN 'PK-CARTON' THEN 30 ELSE 50 END,avg_cost,'OPENING'
 FROM items i WHERE NOT EXISTS(SELECT 1 FROM item_batches b WHERE b.item_id=i.id AND b.batch_no='OPENING-'||i.sku);
INSERT INTO stock_movements(item_id,batch_id,movement_type,quantity_delta,unit_cost,source_type,reference,notes)
 SELECT i.id,b.id,'OPENING',b.qty_received,b.unit_cost,'OPENING','OPENING-BALANCE','Seeded benchmark opening quantity'
 FROM items i JOIN item_batches b ON b.item_id=i.id AND b.batch_no='OPENING-'||i.sku
 WHERE NOT EXISTS(SELECT 1 FROM stock_movements sm WHERE sm.source_type='OPENING' AND sm.item_id=i.id);
INSERT INTO bom_headers(product_item_id,version_no,batch_yield,tolerance_percent,active,notes)
 SELECT i.id,1,200,3,TRUE,'Benchmark batch: 200 packets of Murukku 200 g' FROM items i WHERE i.sku='FG-MURUKKU-200'
 AND NOT EXISTS(SELECT 1 FROM bom_headers b WHERE b.product_item_id=i.id AND b.version_no=1);
INSERT INTO bom_lines(bom_id,material_item_id,quantity,unit)
 SELECT b.id,i.id,v.qty,v.unit FROM bom_headers b CROSS JOIN (VALUES
 ('RM-FLOUR',40::numeric,'kg'),('RM-OIL',10::numeric,'L'),('RM-SPICE',1.2::numeric,'kg'),('PK-POUCH',200::numeric,'piece'),('PK-CARTON',10::numeric,'piece')
 ) v(sku,qty,unit) JOIN items i ON i.sku=v.sku WHERE b.version_no=1 ON CONFLICT(bom_id,material_item_id) DO NOTHING;
INSERT INTO customer_prices(customer_id,item_id,unit_price)
 SELECT c.id,i.id,50 FROM customers c CROSS JOIN items i WHERE c.code IN ('CUST-001','CUST-002') AND i.sku='FG-MURUKKU-200' ON CONFLICT(customer_id,item_id) DO NOTHING;
INSERT INTO app_settings(setting_key,setting_value) VALUES
 ('seller_name','FoodFlow Demo Foods'),('seller_gstin','33AAAAA0000A1Z5'),('seller_state','Tamil Nadu'),('seller_state_code','33'),
 ('seller_address','Chennai, Tamil Nadu, India'),('valuation_method','WEIGHTED_AVERAGE'),('default_gst_rate','5'),('invoice_prefix','FF')
ON CONFLICT(setting_key) DO NOTHING;
CREATE TABLE IF NOT EXISTS stock_adjustments (
 id BIGSERIAL PRIMARY KEY, item_id BIGINT NOT NULL REFERENCES items(id), quantity_delta NUMERIC(16,3) NOT NULL, reason TEXT NOT NULL, created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS electronic_docs (
 id BIGSERIAL PRIMARY KEY, invoice_id BIGINT NOT NULL REFERENCES invoices(id), doc_type VARCHAR(20) NOT NULL,
 reference_no VARCHAR(120) NOT NULL, payload JSONB NOT NULL DEFAULT '{}'::jsonb, status VARCHAR(20) NOT NULL DEFAULT 'MOCK_GENERATED', created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW(),
 UNIQUE(invoice_id,doc_type)
);
CREATE TABLE IF NOT EXISTS invoice_share_tokens (
 id BIGSERIAL PRIMARY KEY, invoice_id BIGINT NOT NULL REFERENCES invoices(id), token VARCHAR(80) UNIQUE NOT NULL,
 expires_at TIMESTAMP NOT NULL, created_by VARCHAR(100), created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
