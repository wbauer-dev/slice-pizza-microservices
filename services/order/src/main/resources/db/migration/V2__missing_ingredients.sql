-- why the kitchen rejected an order (compensation)
alter table customer_order add column missing_ingredients text[];
