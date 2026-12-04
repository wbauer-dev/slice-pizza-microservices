package demo.slice.order;

import demo.slice.contracts.Address;
import demo.slice.contracts.CancelReason;
import demo.slice.contracts.OrderStatus;
import demo.slice.contracts.PaymentMethod;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** What the API returns for an order. */
record OrderView(
        UUID id,
        OrderStatus status,
        CancelReason cancelReason,
        List<String> missingIngredients,
        String customerName,
        List<Line> items,
        int totalCents,
        PaymentMethod paymentMethod,
        Address address,
        String courierName,
        Instant createdAt,
        List<Step> history) {

    record Line(String pizzaId, Map<String, String> name, List<String> toppings, int unitPriceCents, int quantity) {
    }

    record Step(OrderStatus status, Instant at) {
    }

    static OrderView of(Order o) {
        return new OrderView(
                o.getId(), o.getStatus(), o.getCancelReason(), o.getMissingIngredients(), o.getCustomerName(),
                o.getLines().stream()
                        .map(l -> new Line(l.getPizzaId(), l.getName(), l.getToppings(), l.getUnitPriceCents(), l.getQuantity()))
                        .toList(),
                o.getTotalCents(), o.getPaymentMethod(), o.address(), o.getCourierName(), o.getCreatedAt(),
                o.getHistory().stream().map(h -> new Step(h.getStatus(), h.getAt())).toList());
    }
}
