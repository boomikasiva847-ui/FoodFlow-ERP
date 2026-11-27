# FoodFlow ERP — Order-to-Audit System

A structured internship prototype for a small South Indian packaged-snack manufacturer. It connects the sales loop (salesman order → admin verification → GST invoice → dispatch → receivable/collection) and the production loop (purchase → batch stock → BOM issue → production → finished goods → variance/costing). The source of truth is PostgreSQL; stock book quantities are calculated from the signed stock movement ledger.

> **Prototype boundary:** this project is suitable for a learning/demo environment using synthetic data. It is not statutory accounting/GST software or a production-ready internet service. GSTINs and HSNs in the seed data are illustrative placeholders. The e-invoice/e-way-bill endpoints and Tally XML are mock/export formats only; they do not communicate with GSTN, an IRP or Tally. Validate tax rules with a qualified accountant before real use.

## 1. Technology stack

- Frontend: React 19, JavaScript, Vite, responsive CSS, installable PWA shell.
- Backend: Java 21, Spring Boot 3.4, Spring Web, Spring Security, JDBC.
- Database: PostgreSQL 16, relational tables, SQL seed script, transaction-backed movement journal.
- Documents and reports: Apache PDFBox for PDF, Apache POI for Excel, CSV and Tally-compatible XML export.
- Testing/support: JUnit 5 arithmetic checks, Postman collection, Windows PowerShell benchmark runner, Docker Compose.

This stack keeps the browser UI separate from a Java REST API and uses PostgreSQL transactions so each posted stock movement is recorded together with its source document and batch update.

## 2. Quick start on Windows (recommended)

1. Install Docker Desktop and start it.
2. Extract this ZIP. Open PowerShell in the extracted `food-manufacturing-erp` folder.
3. Copy `.env.example` to `.env`. For a first local demo, the defaults work. Change `DB_PASSWORD` before using it beyond a local demo.
4. Start the complete application:

   ```powershell
   docker compose up --build
   ```

5. Open `http://localhost:5173`. Backend health is `http://localhost:8080/api/health`.
6. Stop with `Ctrl+C`, or run `docker compose down` in another terminal. To delete and reseed all demo data, run `docker compose down -v` and then start again with `docker compose up --build`.

### LAN / phone access

The frontend API uses a same-origin `/api` path and Vite proxies it to the backend. To open the PWA from a phone on the same Wi-Fi, use the computer's LAN address, for example `http://192.168.1.10:5173`. Set `PUBLIC_BASE_URL=http://192.168.1.10:8080` in `.env` so shared invoice links point to an address the phone can reach. Windows Firewall may need to allow ports 5173 and 8080.

### Run without Docker

Install Java 21, Maven 3.9+, Node.js 20+, and PostgreSQL 15+. Create a database named `foodflow_erp`. In PowerShell terminal A:

```powershell
cd backend
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="YOUR_POSTGRES_PASSWORD"
$env:DB_URL="jdbc:postgresql://localhost:5432/foodflow_erp"
mvn spring-boot:run
```

In terminal B:

```powershell
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`. The Vite proxy expects Spring Boot on `localhost:8080` by default. Set `BACKEND_URL` if it runs elsewhere.

## 3. Company setup and user accounts

The normal startup now has demo accounts disabled. On the first visit, the login page displays a one-time **Create company & administrator account** form. The company owner enters the company name, administrator name, a unique username, and a password of at least 10 characters. This creates the first `ADMIN` account and stores the company name in business settings.

After signing in, the Administrator opens **Audit & integrations → Team accounts** to create separate employee accounts. Supported roles are `SALES`, `PRODUCTION`, `AUDITOR`, `OWNER`, and `ADMIN`. Each account has a unique username and a BCrypt password hash. The Administrator can deactivate or reactivate accounts; at least one active Administrator is always required.

| Role | Main access |
|---|---|
| `ADMIN` | Company setup, team accounts, masters, purchasing, order approval, invoicing, dispatch, finance and settings |
| `SALES` | Sales order entry and own-sales information |
| `PRODUCTION` | Production, BOM, purchase receipt and stock/ledger views |
| `AUDITOR` | Read-only audit and business reports |
| `OWNER` | Read-only business dashboard, stock, production, finance and reports |

Demo credentials are available only when `DEMO_ACCOUNTS_ENABLED=true` is set before the first account is seeded. They are for local demonstrations only and must not be used for a real company. If demo accounts have already been seeded into a database, changing the environment variable does not delete them; reset only a disposable demo database to remove those records.

**Customer order flow:** customers do not sign in as Admin or use employee credentials. In this version a customer contacts the company/sales representative; Admin registers the customer master once, and a Sales employee selects that customer and enters the order. A self-service customer login/order portal is not included in this version.

**Prototype security boundary:** the new user directory is database-backed, but this project is still a demonstration prototype, not a production-ready ERP. Before real deployment, add HTTPS/TLS, a hardened session/token strategy, login rate limiting, password reset/change flows, backup/restore procedures, security review, and appropriate company data isolation. The demo GST and e-document functionality must be validated separately with qualified professionals and real providers.

## 4. Main application modules

1. **Dashboard:** today's orders/sales, receivables, stock levels, low-stock and variance indicators.
2. **Orders:** mobile responsive multi-line salesman order form; customer-specific price list; PWA/offline order queue with idempotency key; status view; Admin edit quantity/price, verify finished-goods availability, approve or reject; invoice and dispatch actions.
3. **Masters:** customers, finished products, raw materials, packaging, suppliers, customer-specific price list, GST/HSN and reorder levels.
4. **Inventory & procurement:** stock book/available/expired balances, supplier purchase receipts, purchase register, supplier payment entry/register, FEFO batch list, stock ledger and reason-coded adjustments. Purchase receipts update weighted-average item cost.
5. **BOM & production:** versioned BOM with expected batch yield and tolerance; unit conversion (kg/g, L/ml, pieces, packets and cartons of 20); actual material issues; good output and wastage; batch/expiry; stock update; yield/material variance; cost per good packet and contribution margin; planning suggestions and saved production plans.
6. **Invoices & accounts:** financial-year invoice sequence, line-level HSN/GST, CGST+SGST or IGST, PDF invoice, time-limited share link/WhatsApp, invoice-wise payment allocation, due-date-based receivable ageing, credit notes and sales return batch posting.
7. **Auditor reports:** date-filtered sales register, customer/product sales, GST outward-supply summary, purchase register and purchase line detail, stock summary, stock ledger, production, collections, receivables ageing and supplier payables. Export each report as CSV, XLSX or PDF. Tally-compatible XML is an optional example export.
8. **Field workspace:** GPS visit check-in with browser permission, visit log/map link and salesman-specific customer-wise sales.
9. **Admin/audit/integrations:** before/after audit snapshots for application writes, seller settings, and mock e-invoice/e-way-bill JSON records.

## 5. Benchmark scenario — run exactly once on a fresh database

The SQL seed creates the required customers, materials, packaging, Murukku 200 g, opening stock, customer prices and version 1 BOM. Use the app to perform the nine required steps, or run the automated PowerShell scenario below.

1. Purchase 60 kg flour at ₹45/kg.
2. Run one 200-packet BOM batch, issuing 40 kg flour, 10.5 L oil, 1.2 kg spice, 194 pouches (188 good + 6 damaged), and 9 cartons; report 188 good packets; add ₹1,200 labour and ₹600 power.
3. Salesman A submits 150 packets for Retailer A (Tamil Nadu); Admin approves, invoices and dispatches.
4. Salesman B submits 120 packets for Distributor B (Karnataka); approval must return `BACKORDER` with a 32-packet shortage.
5. Admin records ₹4,000 from Retailer A.
6. Review reports, ledger, GST and cost per packet.

### Expected results

| Check | Expected |
|---|---:|
| Flour closing | 120 kg |
| Oil closing | 19.5 L |
| Spice closing | 3.8 kg |
| Pouches closing | 306 pieces |
| Cartons closing | 21 pieces |
| Finished goods after production | 238 packets |
| Finished goods after Retailer A dispatch | 88 packets |
| Yield variance | −6%, alert |
| Oil consumption variance | +5%, alert |
| Retailer A taxable value | ₹7,500 |
| CGST / SGST | ₹187.50 / ₹187.50 |
| Retailer A invoice total | ₹7,875 |
| Retailer A outstanding after receipt | ₹3,875 |
| Distributor B shortage | 32 packets |

**Costing explanation:** material cost uses weighted-average item cost. Flour average after the 60 kg receipt is `(100×42 + 60×45) / 160 = ₹43.125/kg`. The actual run's materials cost is ₹4,055: flour ₹1,725 + oil ₹1,470 + spice ₹240 + pouches ₹485 + cartons ₹135. Add labour/power ₹1,800 for total run cost ₹5,855. Dividing by 188 good packets gives **₹31.1436 per packet** (approximately ₹31.14). Against a ₹50 selling price, estimated contribution is ₹18.8564 per packet before other unallocated costs/tax/operating expenses. Opening finished-goods valuation was not specified in the brief; the seeded opening FG batch has zero initial unit valuation and is not included in this run's cost-per-packet calculation.

### Automated benchmark runner

For this demo-only script, set `DEMO_ACCOUNTS_ENABLED=true` in `.env` first. Then, on Windows, start a fresh disposable database:

```powershell
docker compose down -v
docker compose up --build -d
```

After the backend reports healthy, run:

```powershell
.\scripts\run-benchmark.ps1
```

The script posts real demo transactions. Do not rerun it against the same database: reset the volume first. It asserts benchmark stock, tax, shortage, cost and outstanding values.

## 6. Useful API groups

Base URL: `http://localhost:8080/api`. All endpoints except health and time-limited invoice share PDFs require HTTP Basic authentication.

- Identity/dashboard: `GET /health`, `GET /me`, `GET /dashboard`
- Masters: `/customers`, `/items`, `/suppliers`, `/price-list`, `/settings`
- Sales: `/orders`, `/orders/{id}/approve`, `/orders/{id}/reject`, `/orders/{id}/invoice`, `/orders/{id}/dispatch`, `/invoices`, `/invoices/{id}/pdf`, `/payments`, `/receivables`, `/invoices/{id}/credit-notes`, `/sales-returns`
- Inventory: `/stock`, `/ledger`, `/batches`, `/purchases`, `/supplier-payments`, `/stock-adjustments`
- Production: `/bom`, `/production/runs`, `/production/variance`, `/planning/suggestions`, `/planning`
- Reports: `/reports/summary`, `/reports/{sales|sales-products|gst|purchases|purchase-lines|stock|stock-ledger|production|collections|outstanding|payables}/{csv|xlsx|pdf}`, `/reports/tally/xml`, `/reports/audit`
- Field/integrations: `/field/visits`, `/field/customer-sales`, `/integrations/einvoice/{invoiceId}`, `/integrations/ewaybill/{invoiceId}`

Import `postman_collection.json` into Postman. Change the collection's username/password variables to switch demo roles.

## 7. Structure

```text
food-manufacturing-erp/
├── backend/
│   ├── src/main/java/com/foodfactory/erp/
│   │   ├── config/       # Security and CORS
│   │   ├── controller/   # REST API modules
│   │   ├── service/      # Sales, stock, costing and audit logic
│   │   └── util/         # Decimal/date helpers
│   ├── src/main/resources/schema.sql
│   ├── src/test/java/    # Benchmark arithmetic tests
│   ├── Dockerfile
│   └── pom.xml
├── frontend/src/
│   ├── components/       # Shared UI controls
│   ├── lib/              # API client and offline queue
│   └── pages/            # Dashboard, Orders, Masters, Inventory,
│                         # Production, Finance, Reports, Field, Admin
├── scripts/              # PowerShell benchmark runner
├── docs/                 # Requirement checklist and demo script
├── docker-compose.yml
├── DESIGN-NOTE.md
└── README.md
```

## 8. Assumptions, controls and remaining boundaries

- Seed GSTINs/HSNs are dummy/illustrative; demo GST rate is 5%. State code 33 vs 29 selects intra/inter-state tax for the benchmark. Real GST rates, HSN classification, tax invoice fields, tax rounding and statutory compliance must be checked before live use.
- `NUMERIC` columns and Java `BigDecimal` are used for quantities and money. Weighted-average item costs are rounded to four decimals; invoice line taxes and totals are rounded to two decimals.
- `stock_balances.quantity` is derived from `stock_movements`. `item_batches.qty_remaining` is maintained in the same database transaction to enable FEFO issue; it can be reconciled against the movement ledger.
- Sales invoices are immutable after posting; adjustments use credit notes. Partial dispatch and sales returns are recorded.
- User identities are in-memory demo users. No persistent user administration, account lifecycle, MFA or external identity provider is included.
- Offline functionality queues newly created orders in that browser's local storage and syncs them with an idempotency key. It is not a complete offline copy of the database; clear browser storage only after the queue is synced.
- FEFO excludes expired lots from usable balances and consumes earliest-expiring non-expired batches first. The prototype supports manual batch/expiry entry; it does not automate all food-safety/recall workflows.
- GPS check-in requires explicit browser location permission. It records visits; it is not a continuous tracking/route-optimisation system.
- Tally XML is a sample sales voucher export and needs mapping/validation in the target Tally company. E-invoice/e-way-bill JSON is mock only.
- Tamil navigation labels are present, but the full application is not yet completely translated.
- Audit log captures user/action/entity and available before/after JSON for app-level changes; it is not cryptographically tamper-proof. Full external audit controls, backups, concurrency/load tests and production hardening remain outside this learning prototype.
- This ZIP supplies source, local run/deploy instructions and demo data. The internship's public Git repository and an up-to-8-minute demo video must still be created by the applicant. Review, understand and personally explain every submitted part.

## 9. Verification status

See [`VERIFICATION-REPORT.md`](VERIFICATION-REPORT.md) for the checks that were run, environmental limitations, benchmark values and exact local verification steps. The included source has not been fully built or runtime-tested in the packaging environment because Maven, Docker and PostgreSQL are unavailable and npm registry access failed. Do not treat a static syntax check as a successful application build.

## 10. Testing

Run Java arithmetic tests with `cd backend; mvn test`. The PowerShell benchmark runner verifies the end-to-end SQL-backed scenario on a fresh Docker database. Also use Postman for role checks and individual endpoints. The archive was statically reviewed when packaged; your local Docker/Maven/npm environment must still perform the actual build/run test.
