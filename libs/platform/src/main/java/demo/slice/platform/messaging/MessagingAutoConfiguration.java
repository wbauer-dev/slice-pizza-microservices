package demo.slice.platform.messaging;

import demo.slice.contracts.MessageTypes;
import demo.slice.contracts.Messaging;
import io.micrometer.observation.ObservationRegistry;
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
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@AutoConfiguration(afterName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
@ConditionalOnClass(RabbitTemplate.class)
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
            ObjectProvider<ObservationRegistry> observations) {
        return new PizzaPublisher(rabbitTemplate, appId, observations.getIfAvailable(() -> ObservationRegistry.NOOP));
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
