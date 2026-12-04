-- Transactional outbox (libs/platform OutboxStore / OutboxRelay): messages are written here in the same
-- transaction as the business change and published by the relay afterwards.
create table outbox_message (
    id            bigserial    primary key,
    message_id    varchar(64)  not null unique,
    exchange      varchar(64)  not null,
    routing_key   varchar(128) not null,
    type_id       varchar(128) not null,
    order_id      uuid,
    payload       text         not null,
    trace_context varchar(128),
    created_at    timestamptz  not null default now(),
    attempts      integer      not null default 0,
    last_error    varchar(500),
    published_at  timestamptz
);
create index outbox_message_pending on outbox_message (id) where published_at is null;
