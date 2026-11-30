package com.bufestock.inventory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only endpoints used by the Overview and Reports screens.
 * Quantities are returned in each product's base unit (ML/G/PCS).
 */
@RestController
@RequestMapping("/api")
public class DashboardController {
    private final JdbcTemplate jdbc;

    public DashboardController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/dashboard/summary")
    public Map<String, Object> summary() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalProducts", jdbc.queryForObject(
            "select count(*) from products where active=true", Integer.class));
        result.put("totalStockBase", jdbc.queryForObject("""
            select coalesce(sum(b.remaining_base),0)
            from stock_batches b join products p on p.id=b.product_id
            where p.active=true
            """, java.math.BigDecimal.class));
        result.put("stockValueEur", jdbc.queryForObject("""
            select coalesce(sum(stock.total_base * p.cost_per_base_unit_eur),0)
            from products p
            left join (
                select product_id, sum(remaining_base) as total_base
                from stock_batches group by product_id
            ) stock on stock.product_id=p.id
            where p.active=true
            """, java.math.BigDecimal.class));
        result.put("criticalCount", jdbc.queryForObject("""
            select count(*) from (
                select p.id, coalesce(sum(b.remaining_base),0) as quantity
                from products p left join stock_batches b on b.product_id=p.id
                where p.active=true group by p.id,p.min_stock_base
                having coalesce(sum(b.remaining_base),0)>0
                   and coalesce(sum(b.remaining_base),0)<=p.min_stock_base
            ) critical
            """, Integer.class));
        result.put("emptyCount", jdbc.queryForObject("""
            select count(*) from products p
            where p.active=true and not exists (
                select 1 from stock_batches b
                where b.product_id=p.id and b.remaining_base>0
            )
            """, Integer.class));
        result.put("healthyCount", jdbc.queryForObject("""
            select count(*) from (
                select p.id, coalesce(sum(b.remaining_base),0) as quantity
                from products p left join stock_batches b on b.product_id=p.id
                where p.active=true group by p.id,p.min_stock_base
                having coalesce(sum(b.remaining_base),0)>p.min_stock_base
            ) healthy
            """, Integer.class));
        result.put("categorySummary", categorySummary());
        result.put("attentionProducts", jdbc.queryForList("""
            select p.id as "productId", p.sku, p.name, c.name as category,
                   p.base_unit as "baseUnit", p.min_stock_base as "minimumStockBase",
                   coalesce(sum(b.remaining_base),0) as "quantityBase"
            from products p
            left join categories c on c.id=p.category_id
            left join stock_batches b on b.product_id=p.id
            where p.active=true
            group by p.id,c.name
            having coalesce(sum(b.remaining_base),0)<=p.min_stock_base
            order by coalesce(sum(b.remaining_base),0) asc, p.name
            limit 8
            """));
        result.put("recentMovements", recentMovements(8));
        return result;
    }

    @GetMapping("/reports/stock")
    public Map<String, Object> stockReport() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generatedAt", java.time.Instant.now().toString());
        result.put("products", jdbc.queryForList("""
            select p.id, p.sku, p.name, c.name as category,
                   p.base_unit as "baseUnit", p.min_stock_base as "minimumStockBase",
                   p.cost_per_base_unit_eur as "costPerBaseUnitEur",
                   coalesce(sum(b.remaining_base),0) as "quantityBase",
                   coalesce(sum(b.remaining_base),0)*p.cost_per_base_unit_eur as "stockValueEur",
                   case
                     when coalesce(sum(b.remaining_base),0)=0 then 'EMPTY'
                     when coalesce(sum(b.remaining_base),0)<=p.min_stock_base then 'CRITICAL'
                     else 'NORMAL'
                   end as status
            from products p
            left join categories c on c.id=p.category_id
            left join stock_batches b on b.product_id=p.id
            where p.active=true
            group by p.id,c.name
            order by p.name
            """));
        result.put("categorySummary", categorySummary());
        return result;
    }

    @GetMapping("/stock/movements")
    public List<Map<String, Object>> movements() {
        return recentMovements(100);
    }

    private List<Map<String, Object>> categorySummary() {
        return jdbc.queryForList("""
            select c.id as "categoryId", c.name,
                   count(distinct p.id) as "productCount",
                   coalesce(sum(b.remaining_base),0) as "totalStockBase",
                   coalesce(sum(b.remaining_base*p.cost_per_base_unit_eur),0) as "stockValueEur"
            from categories c
            left join products p on p.category_id=c.id and p.active=true
            left join stock_batches b on b.product_id=p.id
            group by c.id,c.name
            order by c.name
            """);
    }

    private List<Map<String, Object>> recentMovements(int limit) {
        return jdbc.queryForList("""
            select m.id, m.product_id as "productId", p.name, p.sku,
                   m.movement_type as "movementType", m.quantity_base as "quantityBase",
                   p.base_unit as "baseUnit", l.code as "locationCode",
                   l.name as "locationName", m.reference_type as "referenceType",
                   m.reference_id as "referenceId", m.note, m.created_at as "createdAt"
            from stock_movements m
            join products p on p.id=m.product_id
            join locations l on l.id=m.location_id
            order by m.created_at desc, m.id desc
            limit ?
            """, limit);
    }
}
