# FoodFlow ERP — Design note

## Data model and architecture

The browser UI is a React/Vite single-page application. It calls a Java 21/Spring Boot REST API. PostgreSQL stores transactional data; the API uses `JdbcTemplate`, database transactions, and Java `BigDecimal` for quantities and money.

Core master tables are `customers`, `suppliers`, `items`, `customer_prices`, `app_settings` and versioned `bom_headers`/`bom_lines`. The sales path is `sales_orders` → `order_lines` → `invoices` → `invoice_lines` → `dispatches`/`dispatch_lines` → `payment_receipts`/`payment_allocations`. Posted invoice changes are represented by `credit_notes`; returns create a new traceable finished-goods batch.

The purchase/production path is `purchase_headers`/`purchase_lines` and `supplier_payments`, then `item_batches` and `stock_movements`. BOM-driven `production_runs` store planned/actual output, overheads, cost and expiry. `production_consumptions` stores each planned/actual material issue and variance. `audit_logs` stores the application user, action, entity, and before/after snapshots. `visit_logs`, `production_plans`, `electronic_docs` and `invoice_share_tokens` support field, planning and integration demonstrations.

## Stock equation and traceability

For each item:

`Closing book quantity = Opening + Purchase receipts + Production receipts + Returns + Adjustments − Production issues − Dispatches − Adjustments out.`

`stock_balances.quantity` is a PostgreSQL view over signed `stock_movements.quantity_delta`; the application does not directly overwrite a stock quantity. Each batch receipt/issue updates `item_batches.qty_remaining` and appends a matching stock movement in the same transaction. `available_quantity` excludes expired batches. FEFO issue orders eligible batches by expiry date, receipt time and batch ID. A stock movement retains `source_type`, `source_id`, `reference`, batch and user so the source document can be traced.

## BOM, unit conversion and variance

For a production quantity `Q` and BOM yield `Y`:

`Scale = Q / Y`

`Planned material quantity = BOM line quantity × Scale`

`Material variance % = (Actual issue − Planned issue) / Planned issue × 100`

`Yield variance % = (Actual good packets − Planned output) / Planned output × 100`

A variance is flagged when its absolute percentage exceeds the BOM tolerance (3% in the mandatory benchmark). Units are normalised to each item's stored base unit; common conversions include kg↔g, L↔ml and carton↔packet (20 packets/carton).

## Costing policy

Raw material and packaging valuation uses weighted-average item cost. A purchase updates the moving average:

`New average = (Old quantity × Old average + Receipt quantity × Receipt unit rate) / (Old quantity + Receipt quantity)`

For one run:

`Run material cost = Σ(Actual issue quantity × weighted-average item cost)`

`Total run cost = Material cost + Labour + Power + Gas + Other overhead`

`Cost per good packet = Total run cost / Actual good packets`

`Contribution per packet = Selling price − Cost per good packet`

For the benchmark, flour's weighted average after a 60 kg receipt at ₹45/kg is ₹43.125/kg. Actual material cost is ₹4,055; with ₹1,800 labour/power, total run cost is ₹5,855. Divided by 188 good packets, cost per packet is ₹31.1436 (approx. ₹31.14). The initial 50 finished packets have no valuation in the problem statement; the demo seed uses zero opening value and excludes them from this run's cost calculation.

## GST and security assumptions

The demo scenario applies 5% GST. Seller state code 33 and customer state code 33 produce CGST/SGST; state code 29 produces IGST. Financial-year invoice numbers are allocated using a database upsert sequence. Invoice PDF includes seller/buyer GST fields, HSN, place of supply, line values and tax split. Seed GSTINs and HSN are dummy values; the invoice is a prototype, not a statutory compliance claim.

Spring Security provides BCrypt-encoded in-memory demo users with method-level role checks: ADMIN, SALES, PRODUCTION, AUDITOR and OWNER. Sales users see their own orders and customer sales; auditors and owners are read-only. Replace in-memory users and hard-coded demo credentials with a persistent identity system before deployment.

## Benchmark assumptions

The Murukku 200 g BOM produces 200 expected packets from 40 kg flour, 10 L oil, 1.2 kg spice, 200 pouches and 10 cartons. The run issues 40 kg flour, 10.5 L oil, 1.2 kg spice, 194 pouches (188 good plus six damaged) and nine cartons; output is 188 good packets. The resulting yield variance is −6% and oil variance +5%. Retailer A's 150 packets total ₹7,875 including ₹187.50 CGST and ₹187.50 SGST. After a ₹4,000 receipt, due is ₹3,875. Distributor B's request for 120 packets is backordered when only 88 are available, a shortage of 32.
