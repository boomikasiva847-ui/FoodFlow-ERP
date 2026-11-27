param(
  [string]$BaseUrl = "http://localhost:8080/api"
)
$ErrorActionPreference = 'Stop'

function Get-Headers([string]$User) {
  $password = switch ($User) {
    'admin' { 'admin123' }
    'sales' { 'sales123' }
    'sales2' { 'sales123' }
    'production' { 'prod123' }
    default { throw "No demo password configured for $User" }
  }
  $token = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("${User}:$password"))
  return @{ Authorization = "Basic $token" }
}

function Invoke-Erp([string]$Method, [string]$Path, [string]$User = 'admin', $Body = $null) {
  $headers = Get-Headers $User
  $params = @{ Uri = "$BaseUrl$Path"; Method = $Method; Headers = $headers; ErrorAction = 'Stop' }
  if ($null -ne $Body) {
    $params.ContentType = 'application/json'
    $params.Body = ConvertTo-Json -InputObject $Body -Depth 30 -Compress
  }
  return Invoke-RestMethod @params
}

function Assert-Number($Actual, [decimal]$Expected, [string]$Label, [decimal]$Tolerance = 0.001) {
  $difference = [Math]::Abs(([decimal]$Actual) - $Expected)
  if ($difference -gt $Tolerance) { throw "$Label expected $Expected but received $Actual" }
  Write-Host "PASS  $Label = $Actual" -ForegroundColor Green
}

Write-Host "FoodFlow benchmark. Use a fresh database; this script posts real transactions." -ForegroundColor Cyan
Write-Host "For a clean rerun: docker compose down -v ; docker compose up --build -d" -ForegroundColor Yellow
$health = Invoke-Erp 'GET' '/health'
if ($health.status -ne 'UP') { throw 'Backend health check did not return UP.' }

# 1. Purchase 60 kg flour at Rs 45/kg.
$purchase = Invoke-Erp 'POST' '/purchases' 'admin' @{
  supplierId = 1; supplierInvoiceNo = 'BENCH-FLOUR-60'; purchaseDate = (Get-Date).ToString('yyyy-MM-dd');
  notes = 'Internship benchmark'; lines = @(@{ itemId = 1; quantity = 60; unit = 'kg'; rate = 45; gstRate = 5; batchNo = 'BENCH-FLOUR-60'; expiryDate = $null })
}
Write-Host "Purchase posted: $($purchase.purchaseNo)"

# 2. Produce one BOM batch with 188 good packets, 6 damaged pouches, 9 cartons.
$production = Invoke-Erp 'POST' '/production/runs' 'production' @{
  bomId = 1; plannedOutput = 200; actualGood = 188; scrapQty = 6;
  labourCost = 1200; powerCost = 600; gasCost = 0; otherOverhead = 0;
  batchNo = 'BENCH-MURUKKU-001'; expiryDate = $null; notes = 'Internship benchmark';
  actualConsumption = @{ '1' = 40; '2' = 10.5; '3' = 1.2; '4' = 194; '5' = 9 }
}
Assert-Number $production.yieldVariancePercent -6 'Yield variance %'
Assert-Number $production.unitCostPerPacket 31.1436 'Cost per packet' 0.01

# 3–5. Salesman A places order; admin approves, invoices and dispatches it.
$orderA = Invoke-Erp 'POST' '/orders' 'sales' @{
  idempotencyKey = [guid]::NewGuid().ToString(); customerId = 1; notes = 'Benchmark Retailer A';
  lines = @(@{ itemId = 6; quantity = 150; discountPercent = 0 })
}
$approvedA = Invoke-Erp 'POST' "/orders/$($orderA.orderId)/approve" 'admin' @{}
if ($approvedA.status -ne 'APPROVED') { throw 'Retailer A order did not pass stock approval.' }
$invoice = Invoke-Erp 'POST' "/orders/$($orderA.orderId)/invoice" 'admin' @{}
Assert-Number $invoice.taxable 7500 'Retailer A taxable value'
Assert-Number $invoice.cgst 187.50 'Retailer A CGST'
Assert-Number $invoice.sgst 187.50 'Retailer A SGST'
Assert-Number $invoice.total 7875 'Retailer A invoice total'
$dispatch = Invoke-Erp 'POST' "/orders/$($orderA.orderId)/dispatch" 'admin' @{}

# 6. Salesman B requests 120 packets; admin approval should flag a 32-packet shortage.
$orderB = Invoke-Erp 'POST' '/orders' 'sales2' @{
  idempotencyKey = [guid]::NewGuid().ToString(); customerId = 2; notes = 'Benchmark Distributor B';
  lines = @(@{ itemId = 6; quantity = 120; discountPercent = 0 })
}
$shortage = $orderB.stockCheck.shortages[0].shortage
Assert-Number $shortage 32 'Distributor B shortage'
$backorder = Invoke-Erp 'POST' "/orders/$($orderB.orderId)/approve" 'admin' @{}
if ($backorder.status -ne 'BACKORDER') { throw "Expected BACKORDER; got $($backorder.status)" }

# 7. Receive Rs 4,000 from Retailer A.
$payment = Invoke-Erp 'POST' '/payments' 'admin' @{
  customerId = 1; invoiceId = $invoice.invoiceId; amount = 4000; paymentMode = 'BANK';
  paymentDate = (Get-Date).ToString('yyyy-MM-dd'); reference = 'BENCH-4000'; notes = 'Benchmark collection'
}

# 8–9. Verify stock and finance reports.
$stock = Invoke-Erp 'GET' '/stock'
function Stock-BySku([string]$Sku) { return $stock | Where-Object { $_.sku -eq $Sku } | Select-Object -First 1 }
Assert-Number (Stock-BySku 'RM-FLOUR').quantity 120 'Flour closing kg'
Assert-Number (Stock-BySku 'RM-OIL').quantity 19.5 'Oil closing L'
Assert-Number (Stock-BySku 'RM-SPICE').quantity 3.8 'Spice closing kg'
Assert-Number (Stock-BySku 'PK-POUCH').quantity 306 'Pouch closing pieces'
Assert-Number (Stock-BySku 'PK-CARTON').quantity 21 'Carton closing pieces'
Assert-Number (Stock-BySku 'FG-MURUKKU-200').quantity 88 'Finished goods after dispatch'
$receivables = Invoke-Erp 'GET' '/receivables'
$retailer = $receivables | Where-Object { $_.customer_id -eq 1 } | Select-Object -First 1
Assert-Number $retailer.outstanding 3875 'Retailer A outstanding'
$null = Invoke-Erp 'GET' '/reports/summary'
$null = Invoke-Erp 'GET' '/reports/purchase-lines/csv'
$null = Invoke-Erp 'GET' '/reports/stock-ledger/csv'
Write-Host "`nAll benchmark assertions passed." -ForegroundColor Green
Write-Host "Production run: $($production.runId); Invoice: $($invoice.invoiceNo); Collection: $($payment.receiptNo)"
