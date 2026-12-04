package demo.slice.payment;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param latency       how long the "bank" takes (divided by the simulation speed)
 * @param declineRate   random declines in addition to the declined test card (0.0 – 1.0)
 */
@ConfigurationProperties("slice.payment")
public record PaymentProperties(@DefaultValue("1200ms") Duration latency, @DefaultValue("0.0") double declineRate) {
}
