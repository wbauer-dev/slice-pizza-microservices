create table pizza (
    id          varchar(64) primary key,
    name        jsonb       not null,
    description jsonb       not null,
    price_cents integer     not null check (price_cents > 0),
    toppings    text[]      not null,
    tags        text[]      not null default '{}',
    available   boolean     not null default true,
    sort_order  integer     not null default 0
);
