package demo.slice.platform.messaging;

import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Idempotent consumers: RabbitMQ delivers at least once, so every consumer records the message ids it has
 * handled. Call {@link #firstDelivery(String)} inside the same transaction as the state change; a redelivered
 * duplicate then becomes a no-op. Each service creates the {@code processed_message} table in its own schema.
 */
public class ProcessedMessages {

    private final JdbcClient jdbc;

    public ProcessedMessages(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @return {@code true} the first time this message id is seen, {@code false} for a duplicate. */
    public boolean firstDelivery(String messageId) {
        if (messageId == null) {
            return true;
        }
        return jdbc.sql("insert into processed_message (message_id) values (?) on conflict do nothing")
                .param(messageId)
                .update() == 1;
    }
}
