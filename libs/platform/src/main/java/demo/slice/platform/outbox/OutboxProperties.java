package demo.slice.platform.outbox;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param enabled         write messages to the outbox table instead of sending them directly (needs the table)
 * @param pollInterval    safety-net polling; normally the relay is woken right after each commit
 * @param confirmTimeout  how long to wait for the broker's publisher confirm
 * @param retention       how long published rows are kept (for inspection) before they are deleted
 */
@ConfigurationProperties("slice.messaging.outbox")
public record OutboxProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("1s") Duration pollInterval,
        @DefaultValue("5s") Duration confirmTimeout,
        @DefaultValue("1h") Duration retention) {
}
