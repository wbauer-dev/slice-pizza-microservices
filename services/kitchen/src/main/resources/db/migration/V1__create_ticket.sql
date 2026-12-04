create table ticket (
    id           uuid primary key,
    order_id     uuid        not null unique,
    items        jsonb       not null,
    status       varchar(16) not null,
    oven         integer,
    bake_millis  bigint      not null,
    received_at  timestamptz not null,
    started_at   timestamptz,
    ready_at     timestamptz,
    picked_up_at timestamptz,
    version      bigint      not null default 0
);
create index ticket_by_status on ticket (status, received_at);

-- idempotent consumers (platform: ProcessedMessages)
create table processed_message (
    message_id   varchar(64) primary key,
    processed_at timestamptz not null default now()
);
