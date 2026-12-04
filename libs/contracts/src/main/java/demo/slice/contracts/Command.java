package demo.slice.contracts;

import java.util.List;
import java.util.UUID;

/** Commands are sent by the order service (the saga orchestrator) to exactly one participant. */
public sealed interface Command extends PizzaMessage {

    record AuthorizePayment(UUID orderId, String customerId, int amountCents, PaymentMethod method) implements Command {
    }

    record RefundPayment(UUID orderId, int amountCents) implements Command {
    }

    record PrepareOrder(UUID orderId, List<OrderItem> items) implements Command {
    }

    record DispatchDelivery(UUID orderId, String customerId, String customerName, Address address) implements Command {
    }
}
