alter table ticket add column missing_ingredients text[];
alter table ticket add column rejected_at timestamptz;

-- The topping vocabulary of the catalog; everything is in stock at the start.
create table ingredient (
    name       varchar(64) primary key,
    available  boolean     not null default true,
    changed_at timestamptz not null default now()
);
insert into ingredient (name) values
    ('tomato'), ('cream'),
    ('mozzarella'), ('gorgonzola'), ('parmesan'),
    ('salami'), ('spicy-salami'), ('ham'), ('prosciutto'), ('tuna'),
    ('basil'), ('mushrooms'), ('olives'), ('onions'), ('peppers'), ('chili'),
    ('rucola'), ('artichokes'), ('pineapple'), ('cherry-tomatoes');
