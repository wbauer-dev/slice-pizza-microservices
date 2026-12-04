package demo.slice.platform.messaging;

import demo.slice.contracts.MessageTypes;
import demo.slice.contracts.Messaging;
import io.micrometer.observation.ObservationRegistry;
import demo.slice.platform.outbox.MicrometerTraceContextCarriers;
import demo.slice.platform.outbox.OutboxHealthIndicator;
import demo.slice.platform.outbox.OutboxProperties;
import demo.slice.platform.outbox.OutboxRelay;
import demo.slice.platform.outbox.OutboxStore;
import demo.slice.platform.outbox.TraceContextCarrier;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import javax.sql.DataSource;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.DefaultJacksonJavaTypeMapper;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@AutoConfiguration(afterName = {
        "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration",
        "org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration" })
@ConditionalOnClass(RabbitTemplate.class)
@EnableConfigurationProperties(OutboxProperties.class)
public class MessagingAutoConfiguration {

    /**
     * JSON bodies; the logical type name (e.g. "payment.authorized") travels in the __TypeId__ header, so a
     * queue can carry several message types and the consumer never needs the producer's class names.
     */
    @Bean
    JacksonJsonMessageConverter pizzaMessageConverter() {
        var typeMapper = new DefaultJacksonJavaTypeMapper();
        typeMapper.setIdClassMapping(MessageTypes.idClassMapping());
        var converter = new JacksonJsonMessageConverter();
        converter.setJavaTypeMapper(typeMapper);
        converter.setCreateMessageIds(true);
        return converter;
    }

    @Bean
    Declarables pizzaExchanges() {
        return new Declarables(
                new TopicExchange(Messaging.COMMANDS_EXCHANGE, true, false),
                new TopicExchange(Messaging.EVENTS_EXCHANGE, true, false),
                new TopicExchange(Messaging.DEAD_LETTER_EXCHANGE, true, false));
    }

    @Bean
    PizzaPublisher pizzaPublisher(RabbitTemplate rabbitTemplate, @Value("${spring.application.name}") String appId,
            ObjectProvider<ObservationRegistry> observations, ObjectProvider<OutboxStore> outbox) {
        return new PizzaPublisher(rabbitTemplate, appId, observations.getIfAvailable(() -> ObservationRegistry.NOOP),
                outbox.getIfAvailable());
    }

    /** The transactional outbox, for services with a database (each creates the outbox_message table). */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(JdbcClient.class)
    @ConditionalOnBean(DataSource.class)
    @ConditionalOnBooleanProperty(name = "slice.messaging.outbox.enabled", matchIfMissing = true)
    static class OutboxConfiguration {

        @Bean
        OutboxRelay outboxRelay(DataSource dataSource, PlatformTransactionManager transactionManager,
                RabbitTemplate rabbitTemplate, TraceContextCarrier traces, OutboxProperties properties,
                @Value("${spring.application.name}") String appId) {
            return new OutboxRelay(JdbcClient.create(dataSource), new TransactionTemplate(transactionManager),
                    rabbitTemplate, traces, properties, appId);
        }

        @Bean
        OutboxStore outboxStore(DataSource dataSource, JacksonJsonMessageConverter pizzaMessageConverter,
                TraceContextCarrier traces, OutboxRelay relay) {
            return new OutboxStore(JdbcClient.create(dataSource), pizzaMessageConverter, traces, relay);
        }

        @Bean
        @ConditionalOnClass(name = "org.springframework.boot.health.contributor.HealthIndicator")
        OutboxHealthIndicator outboxHealthIndicator(OutboxStore outbox) {
            return new OutboxHealthIndicator(outbox);
        }

        @Bean
        @ConditionalOnClass(MeterBinder.class)
        MeterBinder outboxMetrics(OutboxStore outbox) {
            return registry -> Gauge.builder("pizza.outbox.pending", outbox::pending)
                    .description("messages written but not yet confirmed by RabbitMQ")
                    .register(registry);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class TracingConfiguration {

        @Bean
        @ConditionalOnClass(name = "io.micrometer.tracing.Tracer")
        @ConditionalOnMissingBean
        TraceContextCarrier micrometerTraceContextCarrier(ObjectProvider<io.micrometer.tracing.Tracer> tracer,
                ObjectProvider<io.micrometer.tracing.propagation.Propagator> propagator) {
            var t = tracer.getIfAvailable();
            var p = propagator.getIfAvailable();
            return t != null && p != null ? MicrometerTraceContextCarriers.create(t, p) : TraceContextCarrier.NONE;
        }

        @Bean
        @ConditionalOnMissingBean
        TraceContextCarrier noTraceContextCarrier() {
            return TraceContextCarrier.NONE;
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(JdbcClient.class)
    @ConditionalOnBean(DataSource.class)
    static class IdempotencyConfiguration {

        @Bean
        ProcessedMessages processedMessages(DataSource dataSource) {
            return new ProcessedMessages(JdbcClient.create(dataSource));
        }
    }
}
