package demo.slice.kitchen;

import demo.slice.platform.messaging.Topology;
import java.time.Clock;
import java.util.ArrayList;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class KitchenConfiguration {

    @Bean
    Declarables kitchenQueues() {
        var commands = Topology.kitchenCommands().getDeclarables();
        var events = Topology.kitchenEvents().getDeclarables();
        var all = new ArrayList<Declarable>(commands);
        all.addAll(events);
        return new Declarables(all);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/api/kitchen/**").hasAnyRole("kitchen", "admin")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable()) // stateless API behind the gateway, which enforces CSRF
                .build();
    }
}
