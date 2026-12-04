package demo.slice.notification;

import demo.slice.contracts.Event;
import demo.slice.contracts.MessageTypes;
import demo.slice.contracts.Messaging;
import java.util.ArrayList;
import java.util.List;
import org.springframework.amqp.core.AnonymousQueue;
import org.springframework.amqp.core.Base64UrlNamingStrategy;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

/**
 * Bridges RabbitMQ to the browsers. Every notification instance gets its own exclusive, auto-delete queue
 * bound to all events, so with several instances every one of them sees everything (fan-out), and a browser
 * can be connected to any of them.
 */
@Component
class EventStream {

    record Delivered(String id, String type, Event event) {
    }

    /** Best effort: a slow browser misses events instead of slowing everybody down. */
    private final Sinks.Many<Delivered> sink = Sinks.many().multicast().directBestEffort();

    @RabbitListener(queues = "#{notificationQueue.name}") // one consumer thread → serialized emits
    void on(Event event, @Header(AmqpHeaders.MESSAGE_ID) String messageId) {
        sink.tryEmitNext(new Delivered(messageId, MessageTypes.typeOf(event), event));
    }

    Flux<Delivered> events() {
        return sink.asFlux();
    }

    @Configuration(proxyBeanMethods = false)
    static class Topology {

        @Bean
        AnonymousQueue notificationQueue() {
            return new AnonymousQueue(new Base64UrlNamingStrategy("notification."));
        }

        @Bean
        Declarables notificationBindings(AnonymousQueue notificationQueue) {
            List<Declarable> bindings = new ArrayList<>();
            bindings.add(new Binding(notificationQueue.getName(), Binding.DestinationType.QUEUE,
                    Messaging.EVENTS_EXCHANGE, "#", null));
            return new Declarables(bindings);
        }
    }
}
