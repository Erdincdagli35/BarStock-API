package com.bufestock.inventory;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class InventoryController {
    private final JdbcTemplate jdbc;

    public InventoryController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record CategoryRequest(String name) {}
    public record PackagingRequest(String code, String label, BigDecimal factorToBase) {}
    public record ProductRequest(String sku, String name, Long categoryId, String baseUnit,
                                 BigDecimal minStockBase, BigDecimal costPerBaseUnitEur,
                                 BigDecimal initialStockBase, String initialLocationCode,
                                 List<PackagingRequest> packagingUnits) {}
    public record RecipeItemRequest(Long ingredientProductId, BigDecimal quantityBase) {}
    public record RecipeRequest(List<RecipeItemRequest> items) {}
    public record ReceiptLine(Long productId, Long packagingUnitId, BigDecimal expectedQuantity,
                              BigDecimal receivedQuantity, BigDecimal unitCostEur, LocalDate expiryDate) {}
    public record ReceiptRequest(String invoiceNumber, String locationCode, List<ReceiptLine> lines) {}
    public record TransferLine(Long productId, BigDecimal quantityBase) {}
    public record TransferRequest(String sourceLocationCode, String destinationLocationCode, List<TransferLine> lines) {}
    public record CountLine(Long productId, BigDecimal countedBase) {}
    public record CompleteCountRequest(List<CountLine> items) {}
    public record SaleRequest(Long saleProductId, Integer quantity, String locationCode) {}

    @GetMapping("/health")
    public Map<String, Object> health() {
        jdbc.queryForObject("select 1", Integer.class);
        return Map.of("status", "UP", "database", "UP");
    }

    @GetMapping("/categories")
    public List<Map<String, Object>> categories() {
        return jdbc.queryForList("select id, name from categories order by name");
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createCategory(@RequestBody CategoryRequest request) {
        if (request.name() == null || request.name().isBlank()) throw badRequest("Kategori adı zorunludur.");
        Long id = jdbc.queryForObject("insert into categories(name) values (?) returning id", Long.class, request.name().trim());
        return Map.of("id", id, "name", request.name().trim());
    }

    @GetMapping("/products")
    public List<Map<String, Object>> products() {
        return jdbc.queryForList("""
            select p.id, p.sku, p.name, p.category_id as "categoryId", c.name as "category",
                   p.base_unit as "baseUnit", p.min_stock_base as "minStockBase",
                   p.cost_per_base_unit_eur as "costPerBaseUnitEur", p.active,
                   coalesce(sum(b.remaining_base), 0) as "totalStockBase"
            from products p left join categories c on c.id = p.category_id
            left join stock_batches b on b.product_id = p.id
            where p.active = true
            group by p.id, c.name order by p.name
            """);
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, Object> createProduct(@RequestBody ProductRequest request) {
        if (request.sku() == null || request.sku().isBlank() || request.name() == null || request.name().isBlank())
            throw badRequest("Ürün kodu ve adı zorunludur.");
        if (request.baseUnit() == null || !List.of("ML", "G", "PCS").contains(request.baseUnit()))
            throw badRequest("Temel birim ML, G veya PCS olmalıdır.");
        Long createdId = jdbc.queryForObject("""
            insert into products(sku,name,category_id,base_unit,min_stock_base,cost_per_base_unit_eur)
            values (?,?,?,?,?,?) returning id
            """, Long.class, request.sku().trim(), request.name().trim(), request.categoryId(),
            request.baseUnit(), zero(request.minStockBase()), zero(request.costPerBaseUnitEur()));
        long productId = createdId;
        BigDecimal initialStock = zero(request.initialStockBase());
        if (initialStock.signum() < 0) throw badRequest("Açılış stoğu negatif olamaz.");
        if (initialStock.signum() > 0) {
            long initialLocation = locationId(request.initialLocationCode() == null ? "WAREHOUSE" : request.initialLocationCode());
            long batchId = insertBatch(productId, initialLocation, initialStock, null, "OPENING_STOCK");
            jdbc.update("""
                insert into stock_movements(product_id,location_id,batch_id,movement_type,quantity_base,reference_type,reference_id,note)
                values (?,?,?,'RECEIPT',?,'OPENING_STOCK',?,'Açılış stoğu')
                """, productId, initialLocation, batchId, initialStock, productId);
        }
        if (request.packagingUnits() != null) {
            for (PackagingRequest unit : request.packagingUnits()) {
                if (unit.factorToBase() == null || unit.factorToBase().signum() <= 0) throw badRequest("Paket dönüşüm katsayısı sıfırdan büyük olmalıdır.");
                jdbc.update("insert into packaging_units(product_id,code,label,factor_to_base) values (?,?,?,?)",
                    productId, unit.code(), unit.label(), unit.factorToBase());
            }
        }
        return Map.of("id", productId, "sku", request.sku(), "name", request.name(), "baseUnit", request.baseUnit());
    }

    @GetMapping("/products/{productId}/packaging-units")
    public List<Map<String, Object>> packagingUnits(@PathVariable long productId) {
        return jdbc.queryForList("select id, code, label, factor_to_base as \"factorToBase\" from packaging_units where product_id=? order by factor_to_base", productId);
    }

    @PutMapping("/products/{productId}/recipe")
    @Transactional
    public Map<String, Object> saveRecipe(@PathVariable long productId, @RequestBody RecipeRequest request) {
        requireProduct(productId);
        jdbc.update("delete from recipes where sale_product_id=?", productId);
        Long createdRecipeId = jdbc.queryForObject("insert into recipes(sale_product_id) values (?) returning id", Long.class, productId);
        long recipeId = createdRecipeId;
        if (request.items() == null || request.items().isEmpty()) throw badRequest("Reçetede en az bir bileşen olmalıdır.");
        for (RecipeItemRequest item : request.items()) {
            if (item.quantityBase() == null || item.quantityBase().signum() <= 0) throw badRequest("Reçete miktarı sıfırdan büyük olmalıdır.");
            requireProduct(item.ingredientProductId());
            jdbc.update("insert into recipe_items(recipe_id,ingredient_product_id,quantity_base) values (?,?,?)",
                recipeId, item.ingredientProductId(), item.quantityBase());
        }
        return Map.of("recipeId", recipeId, "saleProductId", productId, "items", request.items().size());
    }

    @GetMapping("/stock")
    public List<Map<String, Object>> stock() {
        return jdbc.queryForList("""
            select p.id as "productId", p.sku, p.name, p.base_unit as "baseUnit",
                   l.code as "locationCode", l.name as "locationName",
                   coalesce(sum(b.remaining_base),0) as "quantityBase",
                   p.min_stock_base as "minimumStockBase"
            from products p cross join locations l
            left join stock_batches b on b.product_id=p.id and b.location_id=l.id
            where p.active=true group by p.id,l.id order by p.name,l.name
            """);
    }

    @PostMapping("/receipts")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, Object> receiveInvoice(@RequestBody ReceiptRequest request) {
        if (request.invoiceNumber() == null || request.invoiceNumber().isBlank() || request.lines() == null || request.lines().isEmpty())
            throw badRequest("Fatura numarası ve en az bir mal kabul satırı zorunludur.");
        long locationId = locationId(request.locationCode() == null ? "WAREHOUSE" : request.locationCode());
        for (ReceiptLine line : request.lines()) {
            if (line == null || line.productId() == null || line.expectedQuantity() == null || line.receivedQuantity() == null ||
                line.expectedQuantity().signum() < 0 || line.receivedQuantity().signum() < 0 ||
                line.receivedQuantity().compareTo(line.expectedQuantity()) > 0)
                throw badRequest("Gelen miktar, beklenen miktarı aşamaz ve negatif olamaz.");
        }
        boolean partial = request.lines().stream().anyMatch(line -> line.receivedQuantity().compareTo(line.expectedQuantity()) < 0);
        Long createdReceiptId = jdbc.queryForObject(
            "insert into supplier_receipts(invoice_number,status,location_id) values (?,?,?) returning id",
            Long.class, request.invoiceNumber().trim(), partial ? "PARTIAL" : "RECEIVED", locationId);
        long receiptId = createdReceiptId;
        for (ReceiptLine line : request.lines()) {
            if (line.expectedQuantity() == null || line.receivedQuantity() == null ||
                line.expectedQuantity().signum() < 0 || line.receivedQuantity().signum() < 0 ||
                line.receivedQuantity().compareTo(line.expectedQuantity()) > 0)
                throw badRequest("Gelen miktar, beklenen miktarı aşamaz ve negatif olamaz.");
            long productId = line.productId();
            requireProduct(productId);
            BigDecimal factor = line.packagingUnitId() == null ? BigDecimal.ONE :
                jdbc.query("select factor_to_base from packaging_units where id=? and product_id=?",
                    rs -> rs.next() ? rs.getBigDecimal(1) : null, line.packagingUnitId(), productId);
            if (factor == null) throw badRequest("Paket birimi bu ürüne ait değil.");
            BigDecimal receivedBase = line.receivedQuantity().multiply(factor);
            jdbc.update("""
                insert into supplier_receipt_items(receipt_id,product_id,packaging_unit_id,expected_quantity,received_quantity,received_base,unit_cost_eur,expiry_date)
                values (?,?,?,?,?,?,?,?)
                """, receiptId, productId, line.packagingUnitId(), line.expectedQuantity(), line.receivedQuantity(),
                receivedBase, zero(line.unitCostEur()), line.expiryDate() == null ? null : Date.valueOf(line.expiryDate()));
            if (receivedBase.signum() > 0) {
                long batchId = insertBatch(productId, locationId, receivedBase, line.expiryDate(), "INVOICE:" + request.invoiceNumber());
                jdbc.update("""
                    insert into stock_movements(product_id,location_id,batch_id,movement_type,quantity_base,reference_type,reference_id)
                    values (?,?,?,'RECEIPT',?,'RECEIPT',?)
                    """, productId, locationId, batchId, receivedBase, receiptId);
                if (line.unitCostEur() != null && line.unitCostEur().signum() > 0)
                    jdbc.update("update products set cost_per_base_unit_eur=? where id=?",
                        line.unitCostEur().divide(factor, 6, java.math.RoundingMode.HALF_UP), productId);
            }
        }
        return Map.of("receiptId", receiptId, "invoiceNumber", request.invoiceNumber(), "status", partial ? "PARTIAL" : "RECEIVED");
    }

    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, Object> transfer(@RequestBody TransferRequest request) {
        long source = locationId(request.sourceLocationCode());
        long destination = locationId(request.destinationLocationCode());
        if (source == destination) throw badRequest("Kaynak ve hedef lokasyon farklı olmalıdır.");
        if (request.lines() == null || request.lines().isEmpty()) throw badRequest("Transfer satırı zorunludur.");
        Long createdTransferId = jdbc.queryForObject(
            "insert into stock_transfers(source_location_id,destination_location_id) values (?,?) returning id",
            Long.class, source, destination);
        long transferId = createdTransferId;
        for (TransferLine line : request.lines()) {
            requirePositive(line.quantityBase());
            requireProduct(line.productId());
            List<Map<String, Object>> consumed = consumeFefo(line.productId(), source, line.quantityBase(), "TRANSFER_OUT", "TRANSFER", transferId);
            for (Map<String, Object> batch : consumed) {
                BigDecimal amount = (BigDecimal) batch.get("quantity");
                LocalDate expiry = (LocalDate) batch.get("expiry");
                long batchId = insertBatch(line.productId(), destination, amount, expiry, "TRANSFER:" + transferId);
                jdbc.update("""
                    insert into stock_movements(product_id,location_id,batch_id,movement_type,quantity_base,reference_type,reference_id)
                    values (?,?,?,'TRANSFER_IN',?,'TRANSFER',?)
                    """, line.productId(), destination, batchId, amount, transferId);
            }
            jdbc.update("insert into stock_transfer_items(transfer_id,product_id,quantity_base) values (?,?,?)",
                transferId, line.productId(), line.quantityBase());
        }
        return Map.of("transferId", transferId, "status", "COMPLETED");
    }

    @PostMapping("/counts")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, Object> startCount(@RequestParam(defaultValue = "BAR") String locationCode) {
        long location = locationId(locationCode);
        Long createdCountId = jdbc.queryForObject("insert into inventory_counts(location_id) values (?) returning id", Long.class, location);
        long countId = createdCountId;
        jdbc.update("""
            insert into inventory_count_items(count_id,product_id,expected_base)
            select ?,p.id,coalesce(sum(b.remaining_base),0)
            from products p left join stock_batches b on b.product_id=p.id and b.location_id=?
            where p.active=true group by p.id
            """, countId, location);
        return Map.of("countId", countId, "items", jdbc.queryForList("""
            select i.product_id as "productId",p.name,i.expected_base as "expectedBase"
            from inventory_count_items i join products p on p.id=i.product_id where i.count_id=? order by p.name
            """, countId));
    }

    @PostMapping("/counts/{countId}/complete")
    @Transactional
    public Map<String, Object> completeCount(@PathVariable long countId, @RequestBody CompleteCountRequest request) {
        Long location = jdbc.query("select location_id from inventory_counts where id=? and status='OPEN'",
            rs -> rs.next() ? rs.getLong(1) : null, countId);
        if (location == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Açık sayım bulunamadı.");
        if (request.items() == null || request.items().isEmpty()) throw badRequest("Sayım sonucu boş olamaz.");
        if (request.items().stream().map(CountLine::productId).distinct().count() != request.items().size())
            throw badRequest("Aynı ürün sayımda birden fazla kez gönderilemez.");
        Integer totalItems = jdbc.queryForObject("select count(*) from inventory_count_items where count_id=?", Integer.class, countId);
        if (totalItems == null || totalItems != request.items().size()) throw badRequest("Sayımda tüm ürünler bir kez girilmelidir.");
        Integer remainingItems = jdbc.queryForObject("select count(*) from inventory_count_items where count_id=? and counted_base is null", Integer.class, countId);
        if (remainingItems == null || remainingItems != request.items().size()) throw badRequest("Sayımda tüm ürünler bir kez girilmelidir.");
        for (CountLine line : request.items()) {
            if (line.countedBase() == null || line.countedBase().signum() < 0) throw badRequest("Sayılan miktar negatif olamaz.");
            BigDecimal expected = jdbc.query("select expected_base from inventory_count_items where count_id=? and product_id=?",
                rs -> rs.next() ? rs.getBigDecimal(1) : null, countId, line.productId());
            if (expected == null) throw badRequest("Ürün bu sayımda bulunamadı.");
            BigDecimal difference = line.countedBase().subtract(expected);
            jdbc.update("update inventory_count_items set counted_base=?,difference_base=? where count_id=? and product_id=?",
                line.countedBase(), difference, countId, line.productId());
            if (difference.signum() > 0) {
                long batch = insertBatch(line.productId(), location, difference, null, "COUNT:" + countId);
                jdbc.update("""
                    insert into stock_movements(product_id,location_id,batch_id,movement_type,quantity_base,reference_type,reference_id,note)
                    values (?,?,?,'COUNT_ADJUSTMENT',?,'COUNT',?,'Sayım fazlası')
                    """, line.productId(), location, batch, difference, countId);
            } else if (difference.signum() < 0) {
                consumeFefo(line.productId(), location, difference.abs(), "COUNT_ADJUSTMENT", "COUNT", countId);
            }
        }
        jdbc.update("update inventory_counts set status='COMPLETED',completed_at=now() where id=?", countId);
        return Map.of("countId", countId, "status", "COMPLETED",
            "differences", jdbc.queryForList("""
                select p.name,i.expected_base as "expectedBase",i.counted_base as "countedBase",i.difference_base as "differenceBase"
                from inventory_count_items i join products p on p.id=i.product_id where i.count_id=? order by p.name
                """, countId));
    }

    @PostMapping("/sales")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, Object> sell(@RequestBody SaleRequest request) {
        if (request.quantity() == null || request.quantity() <= 0) throw badRequest("Satış adedi sıfırdan büyük olmalıdır.");
        requireProduct(request.saleProductId());
        long location = locationId(request.locationCode() == null ? "BAR" : request.locationCode());
        Long createdSaleId = jdbc.queryForObject(
            "insert into sales(sale_product_id,quantity,location_id) values (?,?,?) returning id",
            Long.class, request.saleProductId(), request.quantity(), location);
        long saleId = createdSaleId;
        List<Map<String, Object>> recipe = jdbc.queryForList("""
            select ri.ingredient_product_id as "productId",ri.quantity_base
            from recipes r join recipe_items ri on ri.recipe_id=r.id where r.sale_product_id=?
            """, request.saleProductId());
        if (recipe.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Satılan ürün için reçete tanımlanmamış.");
        for (Map<String, Object> item : recipe) {
            long productId = ((Number) item.get("productId")).longValue();
            BigDecimal required = ((BigDecimal) item.get("quantity_base")).multiply(BigDecimal.valueOf(request.quantity()));
            consumeFefo(productId, location, required, "SALE", "SALE", saleId);
        }
        return Map.of("saleId", saleId, "saleProductId", request.saleProductId(), "quantity", request.quantity(), "status", "COMPLETED");
    }

    private List<Map<String, Object>> consumeFefo(long productId, long locationId, BigDecimal requested,
                                                   String movementType, String referenceType, long referenceId) {
        requirePositive(requested);
        List<Map<String, Object>> batches = jdbc.queryForList("""
            select id,remaining_base,expiry_date from stock_batches
            where product_id=? and location_id=? and remaining_base>0
            order by expiry_date asc nulls last, received_at asc for update
            """, productId, locationId);
        BigDecimal available = batches.stream().map(b -> (BigDecimal)b.get("remaining_base")).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (available.compareTo(requested) < 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Yetersiz stok. Ürün " + productId + ", mevcut: " + available + ", gereken: " + requested);
        BigDecimal remaining = requested;
        List<Map<String, Object>> consumed = new ArrayList<>();
        for (Map<String, Object> batch : batches) {
            if (remaining.signum() <= 0) break;
            BigDecimal batchQty = (BigDecimal) batch.get("remaining_base");
            BigDecimal used = batchQty.min(remaining);
            long batchId = ((Number)batch.get("id")).longValue();
            jdbc.update("update stock_batches set remaining_base=remaining_base-? where id=?", used, batchId);
            jdbc.update("""
                insert into stock_movements(product_id,location_id,batch_id,movement_type,quantity_base,reference_type,reference_id)
                values (?,?,?,?,?,?,?)
                """, productId, locationId, batchId, movementType, used, referenceType, referenceId);
            Object expiryValue = batch.get("expiry_date");
            LocalDate expiry = expiryValue instanceof Date d ? d.toLocalDate() : (LocalDate) expiryValue;
            consumed.add(Map.of("quantity", used, "expiry", expiry == null ? LocalDate.of(9999,12,31) : expiry));
            remaining = remaining.subtract(used);
        }
        return consumed;
    }

    private long insertBatch(long productId, long locationId, BigDecimal quantity, LocalDate expiry, String source) {
        return jdbc.queryForObject("""
            insert into stock_batches(product_id,location_id,expiry_date,remaining_base,source_reference)
            values (?,?,?,?,?) returning id
            """, Long.class, productId, locationId, expiry == null ? null : Date.valueOf(expiry), quantity, source);
    }

    private long locationId(String code) {
        if (code == null) throw badRequest("Lokasyon kodu zorunludur.");
        Long id = jdbc.query("select id from locations where code=?", rs -> rs.next() ? rs.getLong(1) : null, code.toUpperCase());
        if (id == null) throw badRequest("Bilinmeyen lokasyon: " + code);
        return id;
    }

    private void requireProduct(Long id) {
        if (id == null || !Boolean.TRUE.equals(jdbc.query("select exists(select 1 from products where id=? and active=true)",
            rs -> rs.next() && rs.getBoolean(1), id)))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ürün bulunamadı.");
    }

    private void requirePositive(BigDecimal value) {
        if (value == null || value.signum() <= 0) throw badRequest("Miktar sıfırdan büyük olmalıdır.");
    }

    private BigDecimal zero(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }
    private ResponseStatusException badRequest(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
