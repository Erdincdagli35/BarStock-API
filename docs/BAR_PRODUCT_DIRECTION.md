# BarStock — product direction

## Product decision
The product name is **BarStock**. Reposition the former generic buffet/kiosk stock demo as a bar-first inventory and operations product.

Primary customers: cocktail bars, hotel bars, restaurant bars, pubs and venues serving packaged or draft beverages. This is not a POS replacement in its first release. It owns stock, recipes, receiving, transfers, counts, waste and cost/variance reporting. Sales may be entered manually or integrated with a POS later.

## Reusable foundation
- ML, G and PCS base units (KG purchases normalized to G)
- Product-specific packaging conversions (case -> bottle -> ML)
- Partial supplier receiving; actual received quantity only
- Warehouse and BAR locations; transfers and movement history
- Recipe-based ingredient deduction and FEFO where expiry exists
- Inventory counts, EUR base-unit cost and reporting read models

These are foundations, not proof that the current product is already bar-ready.

## Bar domain model

### Ingredient vs sellable menu item
Introduce a product kind:
- INGREDIENT: spirits, wine, beer, syrup, juice, garnish, mixer, coffee, tea and consumables
- SELLABLE: cocktail, mocktail, draft beer serve, wine glass, spirit measure or packaged beverage

A sellable menu item can have a recipe; an ingredient is stock-controlled. Do not assume every inventory product is itself a sale item. Packaged beverages may be sellable without a recipe, but must have an explicit stock deduction strategy.

### Bar catalog and units
Suggested categories:
- Spirits: gin, vodka, rum, tequila, whisky, liqueurs, vermouth, bitters
- Wine and sparkling
- Beer: bottle/can and keg
- Mixers and soft drinks
- Juices, syrups and purees
- Coffee and tea
- Garnishes and fresh ingredients
- Consumables and disposables

Stock base units remain ML for liquids, G for weight-based ingredients and PCS for discrete items. Packaging is configurable per product: case -> bottle -> ML; keg -> ML; bag -> G; garnish -> PCS. Never hard-code a universal bottle size, pour size or case quantity. Normalize purchase cost to EUR per base unit.

### Recipes and serving sizes
A sellable menu item can have recipe lines with ingredient, quantity in base unit, optional variant and optional garnish/consumable. Support single/double and serving sizes such as 30/45/60 ml without duplicating ingredients. Deduct all recipe ingredients atomically. FEFO applies where expiry dates exist; batches without expiry must remain consumable.

### Locations
Keep WAREHOUSE and BAR for MVP. Later support named stations such as Main Bar, Service Well, Terrace Bar, Pool Bar and Hotel Lobby Bar. Transfers must preserve total stock and create auditable movements.

### Waste and staff consumption
Add explicit movement reasons:
- WASTE / SPILLAGE
- STAFF_CONSUMPTION / COMP
- BREAKAGE
- COUNT_ADJUSTMENT

Each adjustment should capture quantity, location, reason, timestamp and actor once authentication exists. Waste must never be represented as a sale.

### Receiving and traceability
Retain partial receiving. Add supplier, purchase unit, actual unit cost, invoice reference, batch/lot reference and optional expiry. Prevent duplicate invoice replay with a business-scoped idempotency constraint.

### Bar reporting
- On-hand quantity/value by location
- Critical stock and reorder suggestions
- Ingredient consumption by recipe/sales
- Theoretical vs actual usage and variance
- Waste/spillage and staff consumption
- Cost per serving and recipe cost
- Supplier purchase cost history
- Stock count differences

Gross margin and sales mix require reliable selling prices/POS data; the current backend does not yet prove these metrics.

## MVP boundaries

### First bar-ready release
1. Bar-specific catalog and categories.
2. Ingredient vs sellable item distinction.
3. ML/G/PCS base units and configurable packaging.
4. Recipes, serving sizes and atomic ingredient deduction.
5. Warehouse/bar stock, receiving, transfer and counts.
6. Waste/spillage and staff-consumption movements.
7. Cost per serving, stock value, low-stock and variance reports.
8. Authentication, roles and business-level data isolation before external pilots.

### Later
- Multiple bars/stations and location hierarchy
- POS integrations and automatic sales import
- Supplier purchase orders and invoice OCR
- Keg tracking, tare/returnable deposits and draft yield
- Cocktail modifiers, happy-hour pricing and menu engineering
- Forecasting and suggested purchasing

## Migration and compatibility principles
- Do not rename or drop existing tables as a cosmetic refactor.
- Use additive Flyway migrations; backfill existing products as INGREDIENT unless existing recipes prove they are sellable items. Review ambiguous records before assigning kind.
- Preserve historical movements, receipts and counts.
- Keep current API routes compatible during transition where practical; document any versioning/deprecation.
- Never seed fictional inventory in a real business environment.
- Do not merge the transformation until schema, API contract, FE workflows, migration tests and regression tests agree.

## Current gaps confirmed from repository review
- Database has generic products; no explicit ingredient/menu-item kind.
- recipes.sale_product_id references the same products table as ingredients.
- Only WAREHOUSE and BAR locations exist; no station hierarchy.
- No explicit waste/spillage or staff-consumption movement types.
- Frontend still says "Merkez Büfe" and uses generic product/category language.
- Authentication and tenant isolation remain critical release blockers; see the QA/security baseline PR.

## Delivery sequence
1. Domain/API contract and migration design.
2. Backend additive schema migration, DTO validation and service layer for product kinds, recipes/serving sizes and waste reasons.
3. Backend integration tests with isolated PostgreSQL.
4. Frontend BarStock navigation, catalog, recipes and stock operation screens.
5. Reporting and acceptance testing with realistic bar workflows.
6. Close security and tenant-isolation release gates before external pilot.

## Naming and rollout
BarStock is the product name in all new documentation, UI copy and product-facing communication. Existing GitHub repository names, Java package names, Railway project/service identifiers and deployed URLs remain unchanged during this transition to avoid breaking build and deployment wiring. Rename those identifiers only in a separate coordinated infrastructure change.
