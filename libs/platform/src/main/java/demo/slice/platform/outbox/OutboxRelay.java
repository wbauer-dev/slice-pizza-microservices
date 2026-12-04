package demo.slice.platform.outbox;

import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.SmartLifecycle;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The read side of the transactional outbox: publishes pending rows in order, waits for the broker's publisher
 * confirm, then marks them as published. Woken right after each commit, plus a slow poll as a safety net.
 * While RabbitMQ is unreachable, rows simply wait and the relay backs off (1 s, 2 s, 4 s … up to 30 s between
 * attempts); the backlog drains as soon as the broker is back.
 *
 * <p>Rows are claimed with {@code FOR UPDATE SKIP LOCKED}, so several instances of a service can relay
 * concurrently without sending a row twice (ordering is then per instance).
 */
public class OutboxRelay implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final int BATCH = 50;

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final RabbitTemplate rabbit;
    private final TraceContextCarrier traces;
    private final OutboxProperties properties;
    private final String appId;

    private final AtomicBoolean drainQueued = new AtomicBoolean();
    private volatile ScheduledExecutorService executor;
    private volatile boolean failing;
    private volatile int failures;
    private volatile long nextAttemptMillis;
    private long polls;

    public OutboxRelay(JdbcClient jdbc, TransactionTemplate tx, RabbitTemplate rabbit, TraceContextCarrier traces,
            OutboxProperties properties, String appId) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.rabbit = rabbit;
        this.traces = traces;
        this.properties = properties;
        this.appId = appId;
    }

    /** Asks for a drain soon; calls while one is already queued are coalesced. */
    public void wakeUp() {
        var running = executor;
        if (running != null && drainQueued.compareAndSet(false, true)) {
            running.execute(() -> {
                drainQueued.set(false);
                drain();
            });
        }
    }

    void drain() {
        if (failing && System.currentTimeMillis() < nextAttemptMillis) {
            return; // backing off
        }
        try {
            while (relayBatch() == BATCH) {
                // keep going while full batches come back
            }
            if (failing) {
                log.info("Outbox relay is publishing again after {} failed attempts", failures);
                failing = false;
                failures = 0;
            }
        } catch (RuntimeException e) {
            if (!failing) {
                log.warn("Outbox relay cannot publish, messages wait in the outbox: {}", e.getMessage());
                failing = true;
            }
            failures++;
            long backoff = Math.min(30_000, 1000L << Math.min(failures - 1, 5));
            nextAttemptMillis = System.currentTimeMillis() + backoff;
        }
    }

    /** @return how many rows were published (stops at the first failure, keeping the order). */
    private int relayBatch() {
        var failure = new AtomicReference<RuntimeException>();
        Integer published = tx.execute(status -> {
            List<Row> rows = jdbc.sql("""
                    select id, message_id, exchange, routing_key, type_id, order_id, payload, trace_context, created_at
                    from outbox_message where published_at is null
                    order by id limit ? for update skip locked""")
                    .param(BATCH)
                    .query(OutboxRelay::row)
                    .list();
            int count = 0;
            for (Row row : rows) {
                try {
                    traces.runWithin(row.traceContext(), "outbox relay " + row.type(),
                            row.orderId() == null ? null : row.orderId().toString(), () -> publish(row));
                    jdbc.sql("update outbox_message set published_at = now() where id = ?").param(row.id()).update();
                    count++;
                } catch (RuntimeException e) {
                    jdbc.sql("update outbox_message set attempts = attempts + 1, last_error = left(?, 500) where id = ?")
                            .params(String.valueOf(e.getMessage()), row.id()).update();
                    failure.set(e);
                    break;
                }
            }
            return count;
        });
        if (failure.get() != null) {
            throw failure.get();
        }
        return published == null ? 0 : published;
    }

    private void publish(Row row) {
        var properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setContentEncoding(StandardCharsets.UTF_8.name());
        properties.setHeader("__TypeId__", row.type());
        properties.setMessageId(row.messageId());
        properties.setType(row.type());
        properties.setAppId(appId);
        properties.setTimestamp(Date.from(row.createdAt()));
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        if (row.orderId() != null) {
            properties.setCorrelationId(row.orderId().toString());
        }
        var message = new Message(row.payload().getBytes(StandardCharsets.UTF_8), properties);
        rabbit.invoke(operations -> {
            operations.send(row.exchange(), row.routingKey(), message);
            operations.waitForConfirmsOrDie(this.properties.confirmTimeout().toMillis());
            return null;
        });
    }

    private void poll() {
        drain();
        if (++polls % 60 == 0) {
            int deleted = jdbc.sql("delete from outbox_message where published_at < now() - make_interval(secs => ?)")
                    .param(properties.retention().toSeconds()).update();
            if (deleted > 0) {
                log.debug("Removed {} published outbox rows", deleted);
            }
        }
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void start() {
        executor = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("outbox-relay").daemon().factory());
        long interval = properties.pollInterval().toMillis();
        executor.scheduleWithFixedDelay(this::poll, interval, interval, TimeUnit.MILLISECONDS);
    }

    @Override
    public void stop() {
        var running = executor;
        executor = null;
        if (running != null) {
            running.shutdown();
            try {
                running.awaitTermination(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public boolean isRunning() {
        return executor != null;
    }

    /** Start after the listeners and the RabbitMQ infrastructure, stop before them. */
    @Override
    public int getPhase() {
        return Integer.MAX_VALUE - 1000;
    }

    private record Row(long id, String messageId, String exchange, String routingKey, String type, UUID orderId,
            String payload, String traceContext, Instant createdAt) {
    }

    private static Row row(ResultSet rs, int rowNum) throws SQLException {
        return new Row(rs.getLong("id"), rs.getString("message_id"), rs.getString("exchange"), rs.getString("routing_key"),
                rs.getString("type_id"), rs.getObject("order_id", UUID.class), rs.getString("payload"),
                rs.getString("trace_context"), rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
