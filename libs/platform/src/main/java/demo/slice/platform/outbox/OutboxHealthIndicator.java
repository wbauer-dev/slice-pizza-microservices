package demo.slice.platform.outbox;

import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;

/**
 * {@code /actuator/health/outbox}: how many messages wait to be published and for how long. Always UP – a
 * backlog is expected while RabbitMQ is down and must not take the service out of rotation. The ops panel shows it.
 */
public class OutboxHealthIndicator extends AbstractHealthIndicator {

    private final OutboxStore outbox;

    public OutboxHealthIndicator(OutboxStore outbox) {
        this.outbox = outbox;
    }

    @Override
    protected void doHealthCheck(Health.Builder builder) {
        builder.up()
                .withDetail("pending", outbox.pending())
                .withDetail("oldestPendingSeconds", outbox.oldestPendingAge().toSeconds());
    }
}
