package demo.slice.order;

import demo.slice.platform.messaging.Topology;
import java.time.Clock;
import java.util.ArrayList;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class OrderConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** The queue this service consumes ... */
    @Bean
    Declarables orderEventsQueue() {
        return Topology.orderEvents();
    }

    /** ... and, as orchestrator, the command queues it sends to: commands wait there while a participant is down. */
    @Bean
    Declarables commandQueues() {
        var declarables = new ArrayList<Declarable>();
        declarables.addAll(Topology.paymentCommands().getDeclarables());
        declarables.addAll(Topology.kitchenCommands().getDeclarables());
        declarables.addAll(Topology.deliveryCommands().getDeclarables());
        return new Declarables(declarables);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/orders").hasRole("customer")
                        .requestMatchers("/api/orders/**").authenticated()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable()) // stateless API behind the gateway, which enforces CSRF
                .build();
    }
}
