# FoodFlow ERP – Company setup and everyday workflow

## A. First-time company setup

1. Start the application and open `http://localhost:5173`.
2. On the first launch, select the displayed company setup form.
3. Enter the factory/company name, owner/administrator name, a unique username and a strong password (at least 10 characters).
4. Submit once. This creates the first `ADMIN` account. The initial account belongs to the company owner or the person responsible for administering the ERP.
5. Sign in with the newly created username/password. Do not use another company's or another employee's account.
6. Open **Audit & integrations → Team accounts**.
7. Create one account for each employee and assign the correct role: `SALES`, `PRODUCTION`, `AUDITOR`, `OWNER` or `ADMIN`.
8. Give each employee their username and a temporary password securely. Do not share the Administrator account.

The one-time setup endpoint is closed after the first user is created. A company cannot publicly create another first Administrator after setup; an existing Administrator manages all additional accounts.

## B. Who enters a customer's order?

This version is a company-staff ERP, not a public customer shopping site. A customer does not sign in as Admin and must never be given employee credentials.

1. The customer calls, visits, emails or messages the food company to request products.
2. Admin creates the customer master record once in **Masters & price list → Customers**. It contains the retailer/distributor business information and credit terms.
3. A Sales employee signs in with their own `SALES` account, opens **Sales orders**, selects the registered customer, chooses finished products, enters quantities and submits the order.
4. Admin reviews the order and the finished stock availability. Admin approves or rejects it. A shortage should be resolved through production or purchasing before approval.
5. If approved, Admin generates the tax invoice.
6. Warehouse/dispatch staff follow the dispatch record and hand goods to the transporter/customer. Dispatch updates stock through ledger movements.
7. Accounts records customer collections against invoices and reviews outstanding balances.
8. Production records raw-material consumption and finished output using the active BOM.
9. Auditor reviews reports and audit history. Owner reviews the business dashboard and reports.

A separate customer portal (customer username/password, online catalogue, cart and customer-submitted order) is not included in this build.

## C. Role guide

| Role | Use this account for | Do not share it with |
|---|---|---|
| ADMIN | Configuration, staff accounts, approvals, invoices, dispatch, finance | Sales and customers |
| SALES | Customer orders and own-sales work | Other salespeople |
| PRODUCTION | BOM, production and material/finished stock operations | Office staff |
| AUDITOR | Read-only reports and verification | Transaction operators |
| OWNER | Read-only business monitoring | Employees |

## D. Demo-only mode

To seed the original sample accounts on a new, disposable database, set `DEMO_ACCOUNTS_ENABLED=true` before the first startup. The demo passwords are not suitable for real use. Setting it to false later does not delete demo accounts already stored in the database.

## E. Real deployment limitations

The account setup improvement adds persistent database users and role assignment. It does not make this prototype ready for a live food factory. Live deployment still requires HTTPS, stronger session management, rate limiting, password reset/change, monitoring, backups, access review, company/tenant data isolation, security testing, and validation of the GST/accounting workflow.
