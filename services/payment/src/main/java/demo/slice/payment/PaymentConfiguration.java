package demo.slice.payment;

import demo.slice.platform.messaging.Topology;
import java.time.Clock;
import org.springframework.amqp.core.Declarables;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class PaymentConfiguration {

    @Bean
    Declarables paymentCommandsQueue() {
        return Topology.paymentCommands();
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
