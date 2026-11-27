
package com.foodfactory.erp.service;

import com.foodfactory.erp.util.Values;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.*;
import java.sql.Date;
import java.time.*;
import java.util.*;

@Service
public class SalesService {

    private final JdbcTemplate db;
    private final AuditService audit;

    public SalesService(JdbcTemplate db, AuditService audit) {
        this.db = db;
        this.audit = audit;
    }

    private BigDecimal n(Object v) {
        return Values.bd(v);
    }

    private long l(Object v) {
        return Long.parseLong(v.toString());
    }

    private String setting(String key, String fallback) {
        List<String> v = db.query(
            "select setting_value from app_settings where setting_key=?",
            (rs, rn) -> rs.getString(1),
            key
        );
        return v.isEmpty() ? fallback : v.get(0);
    }

    private BigDecimal outstanding(long invoiceId) {
        return n(db.queryForObject(
            "select i.total-coalesce((select sum(a.amount) from payment_allocations a where a.invoice_id=i.id),0)-coalesce((select sum(c.total) from credit_notes c where c.invoice_id=i.id),0) from invoices i where i.id=?",
            BigDecimal.class,
            invoiceId
        ));
    }

    // CREATE SALES ORDER
    @Transactional
    public Map<String, Object> createOrder(
        Map<String, Object> p,
        Authentication auth
    ) {
        String idempotency = Values.str(
            p.get("idempotencyKey"), ""
        ).trim();

        if (!idempotency.isBlank()) {
            List<Map<String, Object>> prior = db.queryForList(
                "select id,order_no,status from sales_orders where idempotency_key=?",
                idempotency
            );

            if (!prior.isEmpty()) {
                Map<String, Object> found = prior.get(0);
                long foundId = ((Number) found.get("id")).longValue();

                return Values.map(
                    "orderId", foundId,
                    "orderNo", found.get("order_no"),
                    "status", found.get("status"),
                    "stockCheck", availability(foundId),
                    "message", "Previously accepted offline order; duplicate submission safely ignored."
                );
            }
        }

        long customerId = l(p.get("customerId"));
        List<?> lines = (List<?>) p.get("lines");

        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException(
                "Order must contain at least one product line"
            );
        }

        LocalDate od = Values.date(p.get("orderDate"));

        Long orderId = db.queryForObject(
            "insert into sales_orders(customer_id,salesman_username,order_date,required_date,notes,status,idempotency_key) values(?,?,?,?,?,'SUBMITTED',?) returning id",
            Long.class,
            customerId,
            auth.getName(),
            Date.valueOf(od),
            p.get("requiredDate") == null ? null :
                Date.valueOf(LocalDate.parse(p.get("requiredDate").toString())),
            p.get("notes"),
            idempotency.isBlank() ? null : idempotency
        );

        BigDecimal taxable = BigDecimal.ZERO;
        Set<Long> seenItems = new HashSet<>();

        for (Object obj : lines) {
            Map<?, ?> line = (Map<?, ?>) obj;
            long itemId = l(line.get("itemId"));

            if (!seenItems.add(itemId)) {
                throw new IllegalArgumentException(
                    "Add each product once per order; increase its quantity instead of adding a duplicate line."
                );
            }

            Map<String, Object> item = db.queryForMap(
                "select * from items where id=? and active=true",
                itemId
            );

            if (!"FINISHED".equals(item.get("category"))) {
                throw new IllegalArgumentException(
                    "Sales orders can contain finished goods only"
                );
            }

            BigDecimal qty = n(line.get("quantity"));

            if (qty.signum() <= 0) {
                throw new IllegalArgumentException(
                    "Order quantity must be positive"
                );
            }

            List<BigDecimal> prices = db.query(
                "select unit_price from customer_prices where customer_id=? and item_id=?",
                (rs, rn) -> rs.getBigDecimal(1),
                customerId,
                itemId
            );

            boolean admin = auth.getAuthorities().stream()
                .anyMatch(x -> x.getAuthority().equals("ROLE_ADMIN"));

            BigDecimal rate =
                (!admin || line.get("unitPrice") == null)
                    ? (prices.isEmpty()
                        ? n(item.get("selling_price"))
                        : prices.get(0))
                    : n(line.get("unitPrice"));

            if (rate.signum() < 0) {
                throw new IllegalArgumentException(
                    "Rate cannot be negative"
                );
            }

            BigDecimal discount =
                line.get("discountPercent") == null
                    ? BigDecimal.ZERO
                    : n(line.get("discountPercent"));

            if (discount.signum() < 0 ||
                discount.compareTo(new BigDecimal("100")) >= 0) {
                throw new IllegalArgumentException(
                    "Discount must be between 0 and 100 percent"
                );
            }

            db.update(
                "insert into order_lines(order_id,item_id,quantity,unit_price,discount_percent) values(?,?,?,?,?)",
                orderId,
                itemId,
                qty,
                rate,
                discount
            );

            taxable = taxable.add(
                qty.multiply(rate).multiply(
                    BigDecimal.ONE.subtract(
                        discount.divide(
                            new BigDecimal("100"),
                            6,
                            RoundingMode.HALF_UP
                        )
                    )
                )
            );
        }

        String orderNo = String.format(
            "SO-%d-%05d",
            od.getYear(),
            orderId
        );

        db.update(
            "update sales_orders set order_no=? where id=?",
            orderNo,
            orderId
        );

        audit.log(auth, "CREATE", "SALES_ORDER", orderId, null, p);

        return Values.map(
            "orderId", orderId,
            "orderNo", orderNo,
            "status", "SUBMITTED",
            "estimatedTaxable", Values.money(taxable),
            "stockCheck", availability(orderId),
            "message", "Order submitted to the factory queue."
        );
    }

    // CHECK STOCK AVAILABILITY
    public Map<String, Object> availability(long orderId) {

        List<Map<String, Object>> lines = db.queryForList(
            "select ol.item_id,i.name,ol.quantity-coalesce(d.shipped,0) required,coalesce(sb.available_quantity,0) available,greatest(ol.quantity-coalesce(d.shipped,0)-coalesce(sb.available_quantity,0),0) shortage from order_lines ol join items i on i.id=ol.item_id left join stock_balances sb on sb.item_id=ol.item_id left join lateral(select sum(dl.quantity) shipped from dispatch_lines dl join dispatches ds on ds.id=dl.dispatch_id where ds.order_id=ol.order_id and dl.item_id=ol.item_id) d on true where ol.order_id=?",
            orderId
        );

        List<Map<String, Object>> shortages = new ArrayList<>();

        for (var r : lines) {
            if (n(r.get("shortage")).signum() > 0) {
                shortages.add(r);
            }
        }

        return Values.map(
            "available", shortages.isEmpty(),
            "lines", lines,
            "shortages", shortages
        );
    }

    // UPDATE SALES ORDER
    @Transactional
    public Map<String, Object> updateOrder(
        long orderId,
        Map<String, Object> p,
        Authentication auth
    ) {
        Map<String, Object> old = db.queryForMap(
            "select * from sales_orders where id=? for update",
            orderId
        );

        if (!Set.of("SUBMITTED", "BACKORDER").contains(old.get("status"))) {
            throw new IllegalStateException(
                "Only submitted/backorder orders can be edited; posted invoices require a credit note."
            );
        }

        Object linesObj = p.get("lines");

        if (linesObj instanceof List<?> lines) {

            if (lines.isEmpty()) {
                throw new IllegalArgumentException(
                    "An order must contain at least one product line."
                );
            }

            List<Map<String, Object>> beforeLines = db.queryForList(
                "select * from order_lines where order_id=? order by id",
                orderId
            );

            Set<Long> seenItems = new HashSet<>();

            db.update(
                "delete from order_lines where order_id=?",
                orderId
            );

            for (Object obj : lines) {

                if (!(obj instanceof Map<?, ?> line)) {
                    throw new IllegalArgumentException(
                        "Each order line must be an object."
                    );
                }

                long itemId = l(line.get("itemId"));

                if (!seenItems.add(itemId)) {
                    throw new IllegalArgumentException(
                        "Each product may appear only once in an order."
                    );
                }

                Map<String, Object> product = db.queryForMap(
                    "select * from items where id=? and active=true",
                    itemId
                );

                if (!"FINISHED".equals(product.get("category"))) {
                    throw new IllegalArgumentException(
                        "Orders may contain finished goods only."
                    );
                }

                BigDecimal quantity = n(line.get("quantity"));
                BigDecimal rate = n(line.get("unitPrice"));

                BigDecimal discount =
                    line.get("discountPercent") == null
                        ? BigDecimal.ZERO
                        : n(line.get("discountPercent"));

                if (quantity.signum() <= 0) {
                    throw new IllegalArgumentException(
                        "Order quantity must be greater than zero."
                    );
                }

                if (rate.signum() < 0) {
                    throw new IllegalArgumentException(
                        "Unit price cannot be negative."
                    );
                }

                if (discount.signum() < 0 ||
                    discount.compareTo(new BigDecimal("100")) >= 0) {
                    throw new IllegalArgumentException(
                        "Discount must be between 0 and less than 100 percent."
                    );
                }

                db.update(
                    "insert into order_lines(order_id,item_id,quantity,unit_price,discount_percent) values(?,?,?,?,?)",
                    orderId,
                    itemId,
                    quantity,
                    rate,
                    discount
                );
            }

            audit.log(
                auth,
                "UPDATE_LINES",
                "SALES_ORDER_LINES",
                orderId,
                beforeLines,
                lines
            );
        }

        if (p.containsKey("notes")) {
            db.update(
                "update sales_orders set notes=? where id=?",
                p.get("notes"),
                orderId
            );
        }

        Map<String, Object> after = db.queryForMap(
            "select * from sales_orders where id=?",
            orderId
        );

        audit.log(auth, "UPDATE", "SALES_ORDER", orderId, old, after);

        return Values.map(
            "orderId", orderId,
            "stockCheck", availability(orderId),
            "message", "Order lines and prices updated; stock must be checked again before approval."
        );
    }

    // APPROVE SALES ORDER
    @Transactional
    public Map<String, Object> approve(
        long orderId,
        Authentication auth
    ) {
        Map<String, Object> o = db.queryForMap(
            "select * from sales_orders where id=? for update",
            orderId
        );

        if (!Set.of("SUBMITTED", "BACKORDER").contains(o.get("status"))) {
            throw new IllegalStateException(
                "Only submitted or backorder orders can be approved"
            );
        }

        Map<String, Object> check = availability(orderId);

        if (!Boolean.TRUE.equals(check.get("available"))) {

            db.update(
                "update sales_orders set status='BACKORDER' where id=?",
                orderId
            );

            audit.log(
                auth,
                "BACKORDER",
                "SALES_ORDER",
                orderId,
                o,
                Values.map("status", "BACKORDER", "stockCheck", check)
            );

            return Values.map(
                "orderId", orderId,
                "status", "BACKORDER",
                "stockCheck", check,
                "message", "Insufficient finished-goods stock. Resolve the shortage or revise the order before approval."
            );
        }

        db.update(
            "update sales_orders set status='APPROVED',approved_by=?,approved_at=now() where id=?",
            auth.getName(),
            orderId
        );

        audit.log(
            auth,
            "APPROVE",
            "SALES_ORDER",
            orderId,
            o,
            Values.map("status", "APPROVED")
        );

        return Values.map(
            "orderId", orderId,
            "status", "APPROVED",
            "message", "Stock verified; order approved."
        );
    }

    // REJECT SALES ORDER
    @Transactional
    public Map<String, Object> reject(
        long orderId,
        Map<String, Object> p,
        Authentication auth
    ) {
        Map<String, Object> o = db.queryForMap(
            "select * from sales_orders where id=? for update",
            orderId
        );

        if (!Set.of("SUBMITTED", "BACKORDER").contains(o.get("status"))) {
            throw new IllegalStateException(
                "This order can no longer be rejected"
            );
        }

        String reason = Values.str(
            p.get("reason"),
            "Rejected by admin"
        );

        db.update(
            "update sales_orders set status='REJECTED',rejected_reason=? where id=?",
            reason,
            orderId
        );

        audit.log(
            auth,
            "REJECT",
            "SALES_ORDER",
            orderId,
            o,
            Values.map("status", "REJECTED", "reason", reason)
        );

        return Values.map(
            "orderId", orderId,
            "status", "REJECTED",
            "reason", reason
        );
    }

    // FINANCIAL YEAR
    private String financialYear(LocalDate d) {
        int y = d.getMonthValue() >= 4
            ? d.getYear()
            : d.getYear() - 1;

        return y + "-" + String.format("%02d", (y + 1) % 100);
    }

    // GENERATE GST INVOICE
    @Transactional
    public Map<String, Object> invoice(
        long orderId,
        Authentication auth
    ) {
        Map<String, Object> order = db.queryForMap(
            "select o.*,c.name customer_name,c.state,c.state_code,c.phone, c.gstin recipient_gstin,c.address customer_address from sales_orders o join customers c on c.id=o.customer_id where o.id=? for update",
            orderId
        );

        List<Map<String, Object>> existing = db.queryForList(
            "select id,invoice_no,total from invoices where order_id=?",
            orderId
        );

        if (!existing.isEmpty()) {
            return Values.map(
                "invoiceId", existing.get(0).get("id"),
                "invoiceNo", existing.get(0).get("invoice_no"),
                "total", existing.get(0).get("total"),
                "message", "Invoice already exists; posted invoice is immutable."
            );
        }

        if (!"APPROVED".equals(order.get("status"))) {
            throw new IllegalStateException(
                "Approve the order and pass stock validation before invoicing"
            );
        }

        List<Map<String, Object>> lines = db.queryForList(
            "select ol.*,i.name,i.hsn,i.gst_rate from order_lines ol join items i on i.id=ol.item_id where ol.order_id=?",
            orderId
        );

        BigDecimal taxable = BigDecimal.ZERO;
        BigDecimal cgst = BigDecimal.ZERO;
        BigDecimal sgst = BigDecimal.ZERO;
        BigDecimal igst = BigDecimal.ZERO;

        boolean inter = !Objects.equals(
            String.valueOf(order.get("state_code")),
            setting("seller_state_code", "33")
        );

        List<Map<String, Object>> computed = new ArrayList<>();

        for (Map<String, Object> line : lines) {

            BigDecimal qty = n(line.get("quantity"));
            BigDecimal rate = n(line.get("unit_price"));
            BigDecimal discountPct = n(line.get("discount_percent"));

            BigDecimal gross = qty.multiply(rate);

            BigDecimal discount = Values.money(
                gross.multiply(discountPct).divide(
                    new BigDecimal("100"),
                    8,
                    RoundingMode.HALF_UP
                )
            );

            BigDecimal base = Values.money(gross.subtract(discount));
            BigDecimal g = n(line.get("gst_rate"));

            BigDecimal tax = Values.money(
                base.multiply(g).divide(
                    new BigDecimal("100"),
                    8,
                    RoundingMode.HALF_UP
                )
            );

            BigDecimal c = inter
                ? BigDecimal.ZERO
                : tax.divide(new BigDecimal("2"), 2, RoundingMode.HALF_UP);

            BigDecimal s = inter
                ? BigDecimal.ZERO
                : tax.subtract(c);

            BigDecimal ig = inter ? tax : BigDecimal.ZERO;

            taxable = taxable.add(base);
            cgst = cgst.add(c);
            sgst = sgst.add(s);
            igst = igst.add(ig);

            computed.add(
                Values.map(
                    "itemId", line.get("item_id"),
                    "name", line.get("name"),
                    "hsn", line.get("hsn"),
                    "quantity", qty,
                    "rate", rate,
                    "discount", discount,
                    "taxable", base,
                    "gstRate", g,
                    "cgst", c,
                    "sgst", s,
                    "igst", ig
                )
            );
        }

        LocalDate date = LocalDate.now();
        String fy = financialYear(date);

        Integer seq = db.queryForObject(
            "insert into invoice_sequences(financial_year,last_number) values(?,1) on conflict(financial_year) do update set last_number=invoice_sequences.last_number+1 returning last_number",
            Integer.class,
            fy
        );

        String invoiceNo = "FF/" + fy + "/" +
            String.format("%05d", seq);

        BigDecimal totalTax = cgst.add(sgst).add(igst);
        BigDecimal total = taxable.add(totalTax);

        Long invoiceId = db.queryForObject(
            "insert into invoices(invoice_no,order_id,invoice_date,financial_year,seller_name,seller_gstin,seller_address,recipient_gstin,place_of_supply,place_state_code,taxable,cgst,sgst,igst,total_tax,total,created_by) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) returning id",
            Long.class,
            invoiceNo,
            orderId,
            Date.valueOf(date),
            fy,
            setting("seller_name", "FoodFlow Demo Foods"),
            setting("seller_gstin", "33AAAAA0000A1Z5"),
            setting("seller_address", "Chennai, Tamil Nadu, India"),
            order.get("recipient_gstin"),
            order.get("state"),
            order.get("state_code"),
            taxable,
            cgst,
            sgst,
            igst,
            totalTax,
            total,
            auth.getName()
        );

        for (Map<String, Object> line : computed) {
            db.update(
                "insert into invoice_lines(invoice_id,item_id,description,hsn,quantity,rate,discount,taxable,gst_rate,cgst,sgst,igst) values(?,?,?,?,?,?,?,?,?,?,?,?)",
                invoiceId,
                line.get("itemId"),
                line.get("name"),
                line.get("hsn"),
                line.get("quantity"),
                line.get("rate"),
                line.get("discount"),
                line.get("taxable"),
                line.get("gstRate"),
                line.get("cgst"),
                line.get("sgst"),
                line.get("igst")
            );
        }

        db.update(
            "update sales_orders set status='INVOICED' where id=?",
            orderId
        );

        audit.log(
            auth,
            "POST",
            "INVOICE",
            invoiceId,
            null,
            Values.map(
                "invoiceNo", invoiceNo,
                "total", total,
                "lines", computed
            )
        );

        return Values.map(
            "invoiceId", invoiceId,
            "invoiceNo", invoiceNo,
            "taxable", taxable,
            "cgst", cgst,
            "sgst", sgst,
            "igst", igst,
            "totalTax", totalTax,
            "total", total,
            "status", "POSTED"
        );
    }

    // CONSUME FINISHED GOODS
    private void consumeFinished(
        long itemId,
        BigDecimal qty,
        long dispatchId,
        String username
    ) {
        List<Map<String, Object>> batches = db.queryForList(
            "select id,batch_no,qty_remaining from item_batches where item_id=? and qty_remaining>0 and (expiry_date is null or expiry_date>=current_date) order by expiry_date asc nulls last,received_at asc,id asc for update",
            itemId
        );

        BigDecimal remain = qty;

        for (Map<String, Object> b : batches) {

            if (remain.signum() == 0) {
                break;
            }

            BigDecimal take = n(b.get("qty_remaining")).min(remain);

            db.update(
                "update item_batches set qty_remaining=qty_remaining-? where id=?",
                take,
                b.get("id")
            );

            db.update(
                "insert into dispatch_lines(dispatch_id,item_id,batch_id,quantity) values(?,?,?,?)",
                dispatchId,
                itemId,
                b.get("id"),
                take
            );

            db.update(
                "insert into stock_movements(item_id,batch_id,movement_type,quantity_delta,unit_cost,source_type,source_id,reference,notes,created_by) values(?,?,'DISPATCH_OUT',?,(select avg_cost from items where id=?),'DISPATCH',?,?,?,?)",
                itemId,
                b.get("id"),
                take.negate(),
                itemId,
                dispatchId,
                "DSP-" + dispatchId,
                "FEFO batch " + b.get("batch_no"),
                username
            );

            remain = remain.subtract(take);
        }

        if (remain.signum() > 0) {
            throw new IllegalStateException(
                "Insufficient finished-goods batch stock by " + remain + " units"
            );
        }
    }

    // DISPATCH SALES ORDER
    @Transactional
    public Map<String, Object> dispatch(
        long orderId,
        Map<String, Object> p,
        Authentication auth
    ) {
        Map<String, Object> order = db.queryForMap(
            "select * from sales_orders where id=? for update",
            orderId
        );

        if (!Set.of("INVOICED", "PARTIALLY_DISPATCHED")
            .contains(order.get("status"))) {
            throw new IllegalStateException(
                "Create the GST invoice before dispatch"
            );
        }

        Long invoiceId = db.queryForObject(
            "select id from invoices where order_id=? and status='POSTED'",
            Long.class,
            orderId
        );

        List<Map<String, Object>> lines = db.queryForList(
            "select ol.item_id,ol.quantity,i.name,coalesce((select sum(quantity) from dispatch_lines dl join dispatches d on d.id=dl.dispatch_id where d.order_id=ol.order_id and dl.item_id=ol.item_id),0) dispatched from order_lines ol join items i on i.id=ol.item_id where ol.order_id=?",
            orderId
        );

        LocalDate date = Values.date(p.get("dispatchDate"));

        Long dispatchId = db.queryForObject(
            "insert into dispatches(dispatch_no,order_id,invoice_id,dispatch_date,transporter,vehicle_no,delivery_note,created_by) values(?,?,?,?,?,?,?,?) returning id",
            Long.class,
            "DSP-" + System.currentTimeMillis(),
            orderId,
            invoiceId,
            Date.valueOf(date),
            p.get("transporter"),
            p.get("vehicleNo"),
            p.get("deliveryNote"),
            auth.getName()
        );

        BigDecimal shipped = BigDecimal.ZERO;

        for (Map<String, Object> line : lines) {

            BigDecimal ordered = n(line.get("quantity"));
            BigDecimal already = n(line.get("dispatched"));
            BigDecimal remaining = ordered.subtract(already);

            Object req = p.get("quantities");

            BigDecimal dispatchQty = remaining;

            if (req instanceof Map<?, ?> m &&
                m.containsKey(String.valueOf(line.get("item_id")))) {
                dispatchQty = n(
                    m.get(String.valueOf(line.get("item_id")))
                );
            }

            if (dispatchQty.signum() < 0 ||
                dispatchQty.compareTo(remaining) > 0) {
                throw new IllegalArgumentException(
                    "Dispatch quantity exceeds unshipped quantity for " +
                    line.get("name")
                );
            }

            if (dispatchQty.signum() > 0) {
                consumeFinished(
                    ((Number) line.get("item_id")).longValue(),
                    dispatchQty,
                    dispatchId,
                    auth.getName()
                );

                shipped = shipped.add(dispatchQty);
            }
        }

        if (shipped.signum() <= 0) {
            throw new IllegalArgumentException(
                "Enter a positive dispatch quantity for at least one line."
            );
        }

        List<Map<String, Object>> totals = db.queryForList(
            "select ol.quantity,coalesce(sum(dl.quantity),0) shipped from order_lines ol left join dispatches d on d.order_id=ol.order_id left join dispatch_lines dl on dl.dispatch_id=d.id and dl.item_id=ol.item_id where ol.order_id=? group by ol.id,ol.quantity",
            orderId
        );

        boolean complete = totals.stream().allMatch(
            x -> n(x.get("shipped")).compareTo(n(x.get("quantity"))) >= 0
        );

        db.update(
            "update sales_orders set status=? where id=?",
            complete ? "DISPATCHED" : "PARTIALLY_DISPATCHED",
            orderId
        );

        audit.log(
            auth,
            "DISPATCH",
            "DISPATCH",
            dispatchId,
            null,
            Values.map("orderId", orderId, "quantity", shipped)
        );

        return Values.map(
            "dispatchId", dispatchId,
            "quantityShipped", shipped,
            "orderStatus",
            complete ? "DISPATCHED" : "PARTIALLY_DISPATCHED"
        );
    }

    // RECEIVE CUSTOMER PAYMENT
    @Transactional
    public Map<String, Object> payment(
        Map<String, Object> p,
        Authentication auth
    ) {
        long customer = l(p.get("customerId"));
        BigDecimal amount = n(p.get("amount"));

        if (amount.signum() <= 0) {
            throw new IllegalArgumentException(
                "Payment amount must be greater than zero"
            );
        }

        LocalDate date = Values.date(p.get("paymentDate"));

        Long receiptId = db.queryForObject(
            "insert into payment_receipts(customer_id,amount,payment_mode,reference,payment_date,notes,created_by) values(?,?,?,?,?,?,?) returning id",
            Long.class,
            customer,
            amount,
            Values.str(p.get("paymentMode"), "BANK"),
            p.get("reference"),
            Date.valueOf(date),
            p.get("notes"),
            auth.getName()
        );

        db.update(
            "update payment_receipts set receipt_no=? where id=?",
            "REC-" + String.format("%06d", receiptId),
            receiptId
        );

        BigDecimal remain = amount;

        if (p.get("invoiceId") != null) {

            long inv = l(p.get("invoiceId"));

            Map<String, Object> r = db.queryForMap(
                "select o.customer_id from invoices i join sales_orders o on o.id=i.order_id where i.id=?",
                inv
            );

            if (((Number) r.get("customer_id")).longValue() != customer) {
                throw new IllegalArgumentException(
                    "Invoice does not belong to this customer"
                );
            }

            BigDecimal alloc = remain.min(outstanding(inv));

            if (alloc.signum() > 0) {
                db.update(
                    "insert into payment_allocations(receipt_id,invoice_id,amount) values(?,?,?)",
                    receiptId,
                    inv,
                    alloc
                );
            }

            remain = remain.subtract(alloc);

        } else {

            List<Map<String, Object>> open = db.queryForList(
                "select i.id from invoices i join sales_orders o on o.id=i.order_id where o.customer_id=? and i.status='POSTED' order by i.invoice_date,i.id",
                customer
            );

            for (Map<String, Object> x : open) {

                if (remain.signum() <= 0) {
                    break;
                }

                long inv = ((Number) x.get("id")).longValue();
                BigDecimal alloc = remain.min(outstanding(inv));

                if (alloc.signum() > 0) {
                    db.update(
                        "insert into payment_allocations(receipt_id,invoice_id,amount) values(?,?,?)",
                        receiptId,
                        inv,
                        alloc
                    );

                    remain = remain.subtract(alloc);
                }
            }
        }

        audit.log(
            auth,
            "RECEIVE",
            "PAYMENT_RECEIPT",
            receiptId,
            null,
            p
        );

        return Values.map(
            "receiptId", receiptId,
            "receiptNo", "REC-" + String.format("%06d", receiptId),
            "received", amount,
            "allocated", amount.subtract(remain),
            "unallocated", remain
        );
    }

    // CREATE CREDIT NOTE
    @Transactional
    public Map<String, Object> creditNote(
        long invoiceId,
        Map<String, Object> p,
        Authentication auth
    ) {
        Map<String, Object> inv = db.queryForMap(
            "select * from invoices where id=? for update",
            invoiceId
        );

        if (!"POSTED".equals(inv.get("status"))) {
            throw new IllegalStateException(
                "Only a posted invoice can receive a credit note"
            );
        }

        String reason = Values.str(
            p.get("reason"),
            "Sales return/price correction"
        );

        BigDecimal pct = p.get("percent") == null
            ? new BigDecimal("100")
            : n(p.get("percent"));

        if (pct.signum() <= 0 ||
            pct.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException(
                "Credit note percent must be 0 to 100"
            );
        }

        BigDecimal taxable = Values.money(
            n(inv.get("taxable")).multiply(pct).divide(
                new BigDecimal("100"), 8, RoundingMode.HALF_UP
            )
        );

        BigDecimal cgst = Values.money(
            n(inv.get("cgst")).multiply(pct).divide(
                new BigDecimal("100"), 8, RoundingMode.HALF_UP
            )
        );

        BigDecimal sgst = Values.money(
            n(inv.get("sgst")).multiply(pct).divide(
                new BigDecimal("100"), 8, RoundingMode.HALF_UP
            )
        );

        BigDecimal igst = Values.money(
            n(inv.get("igst")).multiply(pct).divide(
                new BigDecimal("100"), 8, RoundingMode.HALF_UP
            )
        );

        BigDecimal total = taxable.add(cgst).add(sgst).add(igst);

        BigDecimal previouslyCredited = n(db.queryForObject(
            "select coalesce(sum(total),0) from credit_notes where invoice_id=?",
            BigDecimal.class,
            invoiceId
        ));

        if (previouslyCredited.add(total).compareTo(n(inv.get("total"))) > 0) {
            throw new IllegalArgumentException(
                "Credit notes cannot exceed the original invoice total."
            );
        }

        Long id = db.queryForObject(
            "insert into credit_notes(credit_note_no,invoice_id,reason,taxable,cgst,sgst,igst,total,created_by) values(?,?,?,?,?,?,?,?,?) returning id",
            Long.class,
            "CN-" + System.currentTimeMillis(),
            invoiceId,
            reason,
            taxable,
            cgst,
            sgst,
            igst,
            total,
            auth.getName()
        );

        boolean fullyCredited =
            previouslyCredited.add(total).compareTo(n(inv.get("total"))) == 0;

        if (fullyCredited) {
            db.update(
                "update invoices set status='CREDITED' where id=?",
                invoiceId
            );
        }

        audit.log(
            auth,
            "CREDIT_NOTE",
            "CREDIT_NOTE",
            id,
            inv,
            Values.map(
                "reason", reason,
                "total", total,
                "previouslyCredited", previouslyCredited
            )
        );

        return Values.map(
            "creditNoteId", id,
            "total", total,
            "invoiceStatus", fullyCredited ? "CREDITED" : "POSTED"
        );
    }

    // SALES RETURN - CORRECTED
    @Transactional
    public Map<String, Object> salesReturn(
        Map<String, Object> p,
        Authentication auth
    ) {
        long invoiceId = l(p.get("invoiceId"));
        long itemId = l(p.get("itemId"));

        BigDecimal qty = n(p.get("quantity"));

        if (qty.signum() <= 0) {
            throw new IllegalArgumentException(
                "Return quantity must be positive"
            );
        }

        Map<String, Object> inv = db.queryForMap(
            "select i.id,i.invoice_no,il.quantity,il.item_id,it.avg_cost," +
            "coalesce((select sum(r.quantity) from sales_returns r " +
            "where r.invoice_id=i.id and r.item_id=il.item_id),0) returned " +
            "from invoices i " +
            "join invoice_lines il on il.invoice_id=i.id " +
            "join items it on it.id=il.item_id " +
            "where i.id=? and il.item_id=?",
            invoiceId,
            itemId
        );

        BigDecimal remaining = n(inv.get("quantity"))
            .subtract(n(inv.get("returned")));

        if (qty.compareTo(remaining) > 0) {
            throw new IllegalArgumentException(
                "Return quantity exceeds invoiced quantity not previously returned"
            );
        }

        String batch = Values.str(
            p.get("batchNo"),
            "RETURN-" + System.currentTimeMillis()
        );

        String returnNo = "RET-" + System.currentTimeMillis();

        // FIX: Long.class added as the expected return type
        Long id = db.queryForObject(
            "insert into sales_returns(return_no,invoice_id,item_id,quantity,reason,batch_no,created_by) values(?,?,?,?,?,?,?) returning id",
            Long.class,
            returnNo,
            invoiceId,
            itemId,
            qty,
            p.get("reason"),
            batch,
            auth.getName()
        );

        Long batchId = db.queryForObject(
            "insert into item_batches(item_id,batch_no,qty_received,qty_remaining,unit_cost,source_type,source_id) values(?,?,?,?,?,'SALES_RETURN',?) returning id",
            Long.class,
            itemId,
            batch,
            qty,
            qty,
            n(inv.get("avg_cost")),
            id
        );

        db.update(
            "insert into stock_movements(item_id,batch_id,movement_type,quantity_delta,unit_cost,source_type,source_id,reference,notes,created_by) values(?,?,'SALES_RETURN_IN',?,?,'SALES_RETURN',?,?,?,?)",
            itemId,
            batchId,
            qty,
            n(inv.get("avg_cost")),
            id,
            batch,
            "Customer return: " +
                Values.str(p.get("reason"), "not specified"),
            auth.getName()
        );

        audit.log(
            auth,
            "RETURN",
            "SALES_RETURN",
            id,
            null,
            p
        );

        return Values.map(
            "returnId", id,
            "quantity", qty,
            "message", "Returned stock added as a traceable batch; issue a credit note separately where appropriate."
        );
    }

    // FETCH SALES ORDERS
    public List<Map<String, Object>> orders(
        String username,
        boolean all
    ) {
        String sql =
            "select o.*,c.name customer_name,c.state,c.state_code,c.phone," +
            "coalesce(st.available,false) stock_available," +
            "coalesce(st.shortage,0) stock_shortage " +
            "from sales_orders o " +
            "join customers c on c.id=o.customer_id " +
            "left join lateral (" +
            "select bool_and(coalesce(sb.available_quantity,0)>=greatest(ol.quantity-coalesce(d.shipped,0),0)) available," +
            "sum(greatest(ol.quantity-coalesce(d.shipped,0)-coalesce(sb.available_quantity,0),0)) shortage " +
            "from order_lines ol " +
            "left join stock_balances sb on sb.item_id=ol.item_id " +
            "left join lateral(" +
            "select sum(dl.quantity) shipped " +
            "from dispatch_lines dl " +
            "join dispatches ds on ds.id=dl.dispatch_id " +
            "where ds.order_id=ol.order_id and dl.item_id=ol.item_id" +
            ") d on true " +
            "where ol.order_id=o.id" +
            ") st on true" +
            (all ? "" : " where o.salesman_username=?") +
            " order by o.created_at desc";

        return all
            ? db.queryForList(sql)
            : db.queryForList(sql, username);
    }
}
