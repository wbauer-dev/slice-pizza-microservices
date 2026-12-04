package demo.slice.order;

import demo.slice.contracts.Address;
import demo.slice.contracts.Command.AuthorizePayment;
import demo.slice.contracts.PaymentMethod;
import demo.slice.platform.messaging.PizzaPublisher;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class OrderService {

    private final OrderRepository orders;
    private final Catalog catalog;
    private final PizzaPublisher publisher;
    private final TransactionTemplate tx;
    private final OrderMetrics metrics;
    private final Clock clock;

    OrderService(OrderRepository orders, Catalog catalog, PizzaPublisher publisher, TransactionTemplate tx,
            OrderMetrics metrics, Clock clock) {
        this.orders = orders;
        this.catalog = catalog;
        this.publisher = publisher;
        this.tx = tx;
        this.metrics = metrics;
        this.clock = clock;
    }

    /** Starts the saga: validate against the catalog (outside the DB transaction), store, ask payment to authorize. */
    OrderView place(String customerId, String customerName, Map<String, Integer> quantities, Address address,
            PaymentMethod paymentMethod) {
        var menu = catalog.pizzas(quantities.keySet());
        var lines = quantities.entrySet().stream().map(entry -> {
            var pizza = menu.get(entry.getKey());
            if (pizza == null || !pizza.available()) {
                throw OrderProblems.pizzaUnavailable(entry.getKey());
            }
            return new OrderLine(pizza.id(), pizza.name(), pizza.toppings(), pizza.priceCents(), entry.getValue());
        }).toList();

        return tx.execute(status -> {
            var order = Order.place(customerId, customerName, lines, address, paymentMethod, Instant.now(clock));
            orders.save(order);
            publisher.publish(new AuthorizePayment(order.getId(), customerId, order.getTotalCents(), paymentMethod));
            var placed = order.placedEvent();
            publisher.publish(placed);
            metrics.count(placed);
            return OrderView.of(order);
        });
    }

    @Transactional(readOnly = true)
    OrderView get(UUID id, String customerId, boolean admin) {
        return orders.findById(id)
                .filter(o -> admin || o.getCustomerId().equals(customerId)) // other people's orders "do not exist"
                .map(OrderView::of)
                .orElseThrow(() -> OrderProblems.notFound(id));
    }

    @Transactional(readOnly = true)
    List<OrderView> list(String customerId, boolean all) {
        var result = all
                ? orders.findAllByOrderByCreatedAtDesc(Limit.of(100))
                : orders.findByCustomerIdOrderByCreatedAtDesc(customerId, Limit.of(50));
        return result.stream().map(OrderView::of).toList();
    }

    /** Sums duplicate lines (the same pizza twice) while keeping the order of first appearance. */
    static Map<String, Integer> quantities(List<OrderController.PlaceOrderRequest.Line> items) {
        Map<String, Integer> result = new LinkedHashMap<>();
        items.forEach(line -> result.merge(line.pizzaId(), line.quantity(), Integer::sum));
        return result;
    }
}
