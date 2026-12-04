package demo.slice.order;

import static demo.slice.contracts.OrderStatus.BAKED;
import static demo.slice.contracts.OrderStatus.CANCELLED;
import static demo.slice.contracts.OrderStatus.DELIVERED;
import static demo.slice.contracts.OrderStatus.OUT_FOR_DELIVERY;
import static demo.slice.contracts.OrderStatus.PAID;
import static demo.slice.contracts.OrderStatus.PAYMENT_PENDING;
import static demo.slice.contracts.OrderStatus.PREPARING;
import static demo.slice.contracts.OrderStatus.REFUND_PENDING;

import demo.slice.contracts.OrderStatus;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Allowed transitions of an order (ARCHITECTURE.md §5.1). Anything else is ignored: a late or duplicated
 * event must never move an order backwards.
 */
final class OrderStateMachine {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = new EnumMap<>(OrderStatus.class);

    static {
        ALLOWED.put(PAYMENT_PENDING, EnumSet.of(PAID, CANCELLED));
        ALLOWED.put(PAID, EnumSet.of(PREPARING, BAKED, REFUND_PENDING));
        ALLOWED.put(PREPARING, EnumSet.of(BAKED));
        ALLOWED.put(BAKED, EnumSet.of(OUT_FOR_DELIVERY));
        ALLOWED.put(OUT_FOR_DELIVERY, EnumSet.of(DELIVERED));
        ALLOWED.put(REFUND_PENDING, EnumSet.of(CANCELLED));
        ALLOWED.put(DELIVERED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED.put(CANCELLED, EnumSet.noneOf(OrderStatus.class));
    }

    private OrderStateMachine() {
    }

    static boolean canMove(OrderStatus from, OrderStatus to) {
        return ALLOWED.get(from).contains(to);
    }
}
