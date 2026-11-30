# BüfeStock API contract (development)

All quantities sent to stock operations are expressed in the product's base unit:
- `ML`: millilitres
- `G`: grams
- `PCS`: pieces

Packaging conversions are product-specific. Example for gin: bottle = 700 ML (`factorToBase: 700`), case = 6 bottles = 4,200 ML (`factorToBase: 4200`). Receipt quantities are entered in the selected packaging unit and persisted as base-unit quantities.

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| GET/POST | `/api/categories` | List/create categories |
| GET/POST | `/api/products` | List/create products |
| GET | `/api/products/{id}/packaging-units` | List product packaging conversions |
| PUT | `/api/products/{id}/recipe` | Replace a sale product recipe |
| GET | `/api/stock` | Product balances by warehouse/bar |
| POST | `/api/receipts` | Confirm invoice delivery; records actual received quantities |
| POST | `/api/transfers` | Transfer stock between locations |
| POST | `/api/counts?locationCode=BAR` | Start a count and snapshot expected quantities |
| POST | `/api/counts/{countId}/complete` | Submit counted quantities and reconcile differences |
| POST | `/api/sales` | Record a sale and deduct recipe ingredients from stock using FEFO |

## Example product

```json
{
  "sku": "GIN-001",
  "name": "Cin",
  "categoryId": 1,
  "baseUnit": "ML",
  "minStockBase": 1400,
  "costPerBaseUnitEur": 0.012,
  "packagingUnits": [
    { "code": "BOTTLE", "label": "Şişe (700 ml)", "factorToBase": 700 },
    { "code": "CASE", "label": "Koli (6 × 700 ml)", "factorToBase": 4200 }
  ]
}
```

## Example recipe and sale

```json
PUT /api/products/12/recipe
{
  "items": [{ "ingredientProductId": 4, "quantityBase": 30 }]
}

POST /api/sales
{
  "saleProductId": 12,
  "quantity": 1,
  "locationCode": "BAR"
}
```

A sale of one recipe product consumes 30 ML from the bar's gin batches. Consumption uses earliest-expiry-first ordering. If available stock is insufficient, the transaction is rolled back and the API returns HTTP 409.

## Example invoice receipt

```json
POST /api/receipts
{
  "invoiceNumber": "FTR-2026-001",
  "locationCode": "WAREHOUSE",
  "lines": [{
    "productId": 4,
    "packagingUnitId": 2,
    "expectedQuantity": 3,
    "receivedQuantity": 2,
    "unitCostEur": 50,
    "expiryDate": "2027-06-30"
  }]
}
```

The receipt status is `PARTIAL` when at least one line arrives short. Only the actual received quantity is added to stock. Cost is stored in EUR per base unit.

## Notes

- Locations are seeded as `WAREHOUSE` (Depo) and `BAR` (Bar).
- Product cost is EUR per base unit. Receipt `unitCostEur` is the price of one selected packaging unit and is divided by its conversion factor.
- Count completion requires every product in the count snapshot to be submitted once.
- Authentication/authorization and multi-tenant business scoping are not part of this initial development API slice and must be completed before production use.

## Dashboard and reporting endpoints

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/dashboard/summary` | Overview KPIs, category aggregates, attention products and recent movements |
| GET | `/api/reports/stock` | Product-level stock report, status and EUR stock value |
| GET | `/api/stock/movements` | Recent stock movement history (latest 100) |

Dashboard and report quantities use each product's base unit. Stock value is calculated as current base-unit balance multiplied by the product's EUR cost per base unit. Product status is `EMPTY`, `CRITICAL` (positive balance at or below minimum), or `NORMAL` (above minimum).
