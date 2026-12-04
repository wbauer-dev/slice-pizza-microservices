create table courier (
    id               varchar(16) primary key,
    name             varchar(64) not null,
    status           varchar(16) not null,
    lat              double precision not null,
    lng              double precision not null,
    delivery_id      uuid,
    assigned_at      timestamptz,
    route            jsonb,
    route_started_at timestamptz,
    route_millis     bigint not null default 0
);

create table delivery (
    id            uuid primary key,
    order_id      uuid         not null unique,
    customer_id   varchar(64)  not null,
    customer_name varchar(200) not null,
    address_label varchar(200) not null,
    lat           double precision not null,
    lng           double precision not null,
    status        varchar(16)  not null,
    courier_id    varchar(16),
    created_at    timestamptz  not null,
    picked_up_at  timestamptz,
    delivered_at  timestamptz
);
create index delivery_waiting on delivery (status, created_at);

-- idempotent consumers (platform: ProcessedMessages)
create table processed_message (
    message_id   varchar(64) primary key,
    processed_at timestamptz not null default now()
);
