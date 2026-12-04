package demo.slice.platform.outbox;

import demo.slice.contracts.PizzaMessage;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The write side of the transactional outbox: the message becomes a row in {@code outbox_message}, in the same
 * database transaction as the business change. Either both are committed or neither is, so a message can no
 * longer get lost between "committed" and "sent". The message id is fixed here; if the relay sends a row twice
 * (crash between publish and mark), the idempotent consumers drop the duplicate.
 */
public class OutboxStore {

    private final JdbcClient jdbc;
    private final MessageConverter converter;
    private final TraceContextCarrier traces;
    private final OutboxRelay relay;

    public OutboxStore(JdbcClient jdbc, MessageConverter converter, TraceContextCarrier traces, OutboxRelay relay) {
        this.jdbc = jdbc;
        this.converter = converter;
        this.traces = traces;
        this.relay = relay;
    }

    public void save(PizzaMessage message, String exchange, String type) {
        var properties = new MessageProperties();
        properties.setMessageId(UUID.randomUUID().toString());
        var body = converter.toMessage(message, properties).getBody();

        jdbc.sql("""
                insert into outbox_message (message_id, exchange, routing_key, type_id, order_id, payload, trace_context)
                values (?, ?, ?, ?, ?, ?, ?)""")
                .params(properties.getMessageId(), exchange, type, type, message.orderId(),
                        new String(body, StandardCharsets.UTF_8), traces.capture())
                .update();

        // Low latency: hand the row to the relay as soon as it is visible to other transactions.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    relay.wakeUp();
                }
            });
        } else {
            relay.wakeUp();
        }
    }

    public long pending() {
        return jdbc.sql("select count(*) from outbox_message where published_at is null").query(Long.class).single();
    }

    public Duration oldestPendingAge() {
        Instant oldest = jdbc.sql("select min(created_at) from outbox_message where published_at is null")
                .query(Instant.class).optional().orElse(null);
        return oldest == null ? Duration.ZERO : Duration.between(oldest, Instant.now());
    }
}
