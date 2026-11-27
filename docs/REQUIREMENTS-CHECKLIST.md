# Internship PDF requirement checklist

Status refers to the code included in this ZIP. “Implemented (prototype)” means an end-to-end local feature exists; it is not a claim of statutory or production readiness.

## Must have

| Requirement | Implementation location | Status |
|---|---|---|
| Login with salesman/admin/production roles | `SecurityConfig`, login, role-filtered navigation and `@PreAuthorize` rules | Implemented (prototype); demo users in memory |
| Product, customer, raw-material and BOM masters | `Masters.jsx`, `InventoryService.saveBom`, master APIs | Implemented |
| Mobile-friendly order entry and admin approval | `Orders.jsx`, `SalesService` | Implemented; responsive browser/PWA |
| GST invoice PDF | `SalesController` invoice/PDF/share APIs | Implemented as demo tax invoice; dummy GST master data |
| Production run updates raw/FG stock | `InventoryService.production`, batch and stock movement journal | Implemented |
| Planned vs actual material/yield and variance | `production_consumptions`, `production_runs`, variance API/UI | Implemented |
| Stock summary and source-linked ledger | `stock_balances` view, `stock_movements`, Inventory page | Implemented |
| Sales register and stock report CSV | Reports endpoints and download UI | Implemented; Excel/PDF also available |

## Should have

| Requirement | Implementation location | Status |
|---|---|---|
| Supplier records and purchases | Masters + Inventory purchase receipt API/UI | Implemented (prototype) |
| Supplier payments | Supplier payment entry/register and payables report | Implemented (prototype); simple allocation by supplier/purchase reference |
| Customer payments/outstanding/ageing | Finance page, payment allocations, receivables report | Implemented |
| Cost per packet with overhead | Production costing using weighted average, labour/power/gas/other overhead | Implemented |
| GST summary | `reports/gst` CSV/XLSX/PDF | Implemented for seeded tax assumptions |
| Variance alerts | BOM tolerance checks and dashboard/report | Implemented |
| Owner dashboard | Shared dashboard summary, read-only owner access | Implemented; not a separate bespoke owner layout |

## Selected stretch goals

| Stretch item | Implementation | Status |
|---|---|---|
| Offline order capture and sync | PWA shell, localStorage queue, idempotency key, online sync | Implemented (limited offline scope) |
| Batch and expiry / FEFO | `item_batches`, batch register, expired exclusion, FEFO issue/dispatch | Implemented (prototype) |
| Reorder levels and low-stock alerts | Item reorder level, stock view, dashboard and Inventory alert | Implemented |
| Production planning | Pending undelivered order demand, suggested batches, saved plans | Implemented (basic planning) |
| Salesman route/visit log and GPS | Permission-based GPS check-in, visit history and map link | Implemented (visit log; not route optimisation) |
| Tally-compatible export | Sample Sales Voucher XML export | Implemented (sample mapping, must validate in Tally) |
| Mock e-invoice/e-way bill | Stored mock JSON payloads, no government API call | Implemented (mock only) |
| Tamil interface | Tamil navigation labels and toggle | Partial; detailed screens are not fully translated |

## Technical expectations

| Technical requirement | Status / note |
|---|---|
| Real relational database and explainable schema | PostgreSQL schema and Docker Compose included |
| Decimal/int-paisa money arithmetic | Java BigDecimal and PostgreSQL NUMERIC used for transactional calculations |
| Stock ledger as source of truth | Book quantities derived from signed movement journal; batches maintained transactionally |
| Traceability to source document | Stock movement source type, source ID, reference, batch and user fields |
| Audit trail with user/time and before/after | Application audit log implemented for core writes; not tamper-proof and not a full database-level audit |
| Posted invoice cancellation via credit note | Credit-note workflow; posted invoices are not edited/deleted |
| Seed data | Idempotent SQL master/opening/BOM seed data |
| Local deployability | Docker Compose and Windows run instructions |

## Submission deliverables that the applicant must still complete

- Create a public GitHub/GitLab repository and push the source with meaningful commit history.
- Record and upload a demo video (max 8 minutes) showing the benchmark in order, including salesman mobile and admin views.
- Verify the local build/run on the applicant's machine and retain test evidence.
- Be able to explain and modify the implementation during the interview.

## Known prototype limits

- Demo users are in-memory; no user-management, MFA or external identity provider.
- No real GSTN/IRP/e-way bill or Tally connection; only local mock/export formats.
- Tamil translation covers navigation labels, not every screen/control.
- GPS is check-in logging, not route optimisation or continuous tracking.
- Offline mode queues orders; master data, reports and full workflows are not offline replicas.
- GSTIN/HSN and GST rates are illustrative; get professional validation before real use.
- Audit log is application-level, not tamper-proof. Add backup/restore, security review and concurrency/load testing before deployment.
