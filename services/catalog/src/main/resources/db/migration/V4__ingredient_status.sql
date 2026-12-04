-- The catalog's copy of the kitchen stock (fed by kitchen.stock.changed events). No row = available.
create table ingredient_status (
    name       varchar(64) primary key,
    available  boolean     not null,
    changed_at timestamptz not null
);
