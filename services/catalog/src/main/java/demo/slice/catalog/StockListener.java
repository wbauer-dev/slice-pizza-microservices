package demo.slice.catalog;

import demo.slice.contracts.Event;
import demo.slice.contracts.Event.IngredientStockChanged;
import demo.slice.contracts.Messaging;
import demo.slice.platform.messaging.Topology;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Keeps the menu honest: pizzas whose ingredients ran out in the kitchen show as sold out. */
@Component
class StockListener {

    private static final Logger log = LoggerFactory.getLogger(StockListener.class);

    private final IngredientStatusRepository ingredients;

    StockListener(IngredientStatusRepository ingredients) {
        this.ingredients = ingredients;
    }

    @RabbitListener(queues = Messaging.CATALOG_EVENTS)
    @Transactional
    public void on(Event event) {
        if (!(event instanceof IngredientStockChanged change)) {
            return;
        }
        ingredients.findById(change.ingredient()).ifPresentOrElse(
                known -> {
                    if (known.apply(change.available(), change.at())) {
                        log.info("Menu: {} is now {}", change.ingredient(), change.available() ? "available" : "out of stock");
                    }
                },
                () -> ingredients.save(new IngredientStatus(change.ingredient(), change.available(), change.at())));
    }

    @Configuration(proxyBeanMethods = false)
    static class Queue {

        @Bean
        Declarables catalogEventsQueue() {
            return Topology.catalogEvents();
        }
    }
}
