package demo.slice.kitchen;

import demo.slice.contracts.Event.IngredientStockChanged;
import demo.slice.contracts.OrderItem;
import demo.slice.platform.messaging.PizzaPublisher;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** What the kitchen has. Unknown ingredients count as available. */
@Component
class Stock {

    private static final Logger log = LoggerFactory.getLogger(Stock.class);

    private final IngredientRepository ingredients;
    private final PizzaPublisher publisher;
    private final Clock clock;

    Stock(IngredientRepository ingredients, PizzaPublisher publisher, Clock clock) {
        this.ingredients = ingredients;
        this.publisher = publisher;
        this.clock = clock;
    }

    /** Ingredients these items need that the kitchen does not have, sorted; empty if all is there. */
    List<String> missing(List<OrderItem> items) {
        Set<String> outOfStock = ingredients.findByAvailableFalse().stream()
                .map(Ingredient::getName)
                .collect(Collectors.toSet());
        if (outOfStock.isEmpty()) {
            return List.of();
        }
        return items.stream()
                .flatMap(item -> item.toppings().stream())
                .filter(outOfStock::contains)
                .collect(Collectors.toCollection(TreeSet::new))
                .stream().toList();
    }

    /** Marks an ingredient as available or out of stock and tells everybody (the catalog updates the menu). */
    @Transactional
    Ingredient set(String name, boolean available) {
        var ingredient = ingredients.findById(name).orElseThrow(() -> KitchenProblems.unknownIngredient(name));
        Instant now = Instant.now(clock);
        if (ingredient.setAvailable(available, now)) {
            publisher.publish(new IngredientStockChanged(name, available, now));
            log.info("Ingredient {} is now {}", name, available ? "available" : "OUT OF STOCK");
        }
        return ingredient;
    }
}
