# 8-minute benchmark demo script

Use a fresh database and only the synthetic seed data. Keep the app in a desktop browser and use mobile responsive mode or a phone for the salesman steps.

| Time | Screen / role | What to show |
|---|---|---|
| 0:00–0:40 | Login / Dashboard | Explain the factory and the two linked loops. Show ADMIN, SALES, PRODUCTION, AUDITOR and OWNER accounts. |
| 0:40–1:20 | Masters / Inventory | Show Retailer A, Distributor B, Murukku 200 g, raw/packaging opening balances and BOM 200 batch yield. |
| 1:20–2:00 | Inventory / Purchase | Post 60 kg flour at ₹45/kg. Explain the weighted-average cost update. |
| 2:00–3:10 | Production | Issue 40 kg flour, 10.5 L oil, 1.2 kg spice, 194 pouches and 9 cartons; record 188 good packets, six damaged pouches, ₹1,200 labour and ₹600 power. Show −6% yield and +5% oil variance, stock movements, cost per packet. |
| 3:10–4:20 | Mobile Salesman A / Admin | Login as `sales`, place 150 Murukku packets for Retailer A. Switch to Admin, show stock check, approve, create GST invoice and download PDF; dispatch the 150 packets. |
| 4:20–5:10 | Mobile Salesman B / Admin | Login as `sales2`, submit 120 packets for Distributor B. Admin approval should show 32 unavailable and leave the order in BACKORDER. |
| 5:10–5:50 | Finance | Record ₹4,000 from Retailer A. Show the ₹3,875 remaining outstanding. |
| 5:50–7:20 | Reports / Inventory | Show flour 120 kg, oil 19.5 L, spice 3.8 kg, pouches 306, cartons 21, finished goods 88. Download sales, GST, purchase line, stock ledger and production reports as CSV/XLSX/PDF. |
| 7:20–8:00 | Audit / Integrations | Show audit events, Tally XML sample, and explicitly state e-invoice/e-way-bill are mock payloads, not government submissions. |

Do not claim a mock IRN or e-way bill is legally valid. Do not show real personal/customer data; use only the supplied synthetic data.
