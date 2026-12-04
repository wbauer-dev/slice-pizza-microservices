create table customer_order (
    id             uuid primary key,
    customer_id    varchar(64)  not null,
    customer_name  varchar(200) not null,
    status         varchar(32)  not null,
    cancel_reason  varchar(32),
    payment_method varchar(32)  not null,
    total_cents    integer      not null,
    address_label  varchar(200) not null,
    address_lat    double precision not null,
    address_lng    double precision not null,
    courier_name   varchar(100),
    created_at     timestamptz  not null,
    updated_at     timestamptz  not null,
    version        bigint       not null default 0
);
create index customer_order_by_customer on customer_order (customer_id, created_at desc);
create index customer_order_by_created on customer_order (created_at desc);

create table order_line (
    order_id         uuid        not null references customer_order (id) on delete cascade,
    line_no          integer     not null,
    pizza_id         varchar(64) not null,
    name             jsonb       not null,
    toppings         text[]      not null,
    unit_price_cents integer     not null,
    quantity         integer     not null,
    primary key (order_id, line_no)
);

create table order_status_change (
    order_id uuid        not null references customer_order (id) on delete cascade,
    seq      integer     not null,
    status   varchar(32) not null,
    at       timestamptz not null,
    primary key (order_id, seq)
);

-- idempotent consumers (platform: ProcessedMessages)
create table processed_message (
    message_id   varchar(64) primary key,
    processed_at timestamptz not null default now()
);
