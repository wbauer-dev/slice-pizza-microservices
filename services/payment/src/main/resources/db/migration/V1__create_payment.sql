create table payment (
    id             uuid primary key,
    order_id       uuid        not null unique,
    amount_cents   integer     not null,
    method         varchar(32) not null,
    status         varchar(32) not null,
    decline_reason varchar(64),
    created_at     timestamptz not null,
    updated_at     timestamptz not null
);

-- idempotent consumers (platform: ProcessedMessages)
create table processed_message (
    message_id   varchar(64) primary key,
    processed_at timestamptz not null default now()
);
