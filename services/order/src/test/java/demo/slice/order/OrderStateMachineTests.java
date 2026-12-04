package demo.slice.order;

import static demo.slice.contracts.OrderStatus.BAKED;
import static demo.slice.contracts.OrderStatus.CANCELLED;
import static demo.slice.contracts.OrderStatus.DELIVERED;
import static demo.slice.contracts.OrderStatus.OUT_FOR_DELIVERY;
import static demo.slice.contracts.OrderStatus.PAID;
import static demo.slice.contracts.OrderStatus.PAYMENT_PENDING;
import static demo.slice.contracts.OrderStatus.PREPARING;
import static demo.slice.contracts.OrderStatus.REFUND_PENDING;
import static org.assertj.core.api.Assertions.assertThat;

import demo.slice.contracts.Address;
import demo.slice.contracts.CancelReason;
import demo.slice.contracts.OrderStatus;
import demo.slice.contracts.PaymentMethod;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OrderStateMachineTests {

    private final Instant now = Instant.parse("2026-12-04T12:00:00Z");

    private Order newOrder() {
        var line = new OrderLine("margherita", Map.of("de", "Margherita"), List.of("tomato"), 950, 2);
        return Order.place("anna", "Anna", List.of(line), new Address("Graben 21", 48.2, 16.37), PaymentMethod.CARD_OK, now);
    }

    @Test
    void happyPathWalksThroughAllStates() {
        var order = newOrder();
        for (OrderStatus next : List.of(PAID, PREPARING, BAKED, OUT_FOR_DELIVERY, DELIVERED)) {
            assertThat(order.moveTo(next, now)).as("→ %s", next).isNotNull();
        }
        assertThat(order.getHistory()).extracting(StatusChange::getStatus)
                .containsExactly(PAYMENT_PENDING, PAID, PREPARING, BAKED, OUT_FOR_DELIVERY, DELIVERED);
        assertThat(order.getTotalCents()).isEqualTo(1900);
    }

    @Test
    void lateOrDuplicateEventsNeverMoveBackwards() {
        var order = newOrder();
        order.moveTo(PAID, now);
        order.moveTo(PREPARING, now);

        assertThat(order.moveTo(PAID, now)).isNull();
        assertThat(order.moveTo(PREPARING, now)).isNull();
        assertThat(order.getStatus()).isEqualTo(PREPARING);
        assertThat(order.getHistory()).hasSize(3);
    }

    @Test
    void declinedPaymentCancelsDirectly() {
        var order = newOrder();
        var event = order.cancel(CancelReason.PAYMENT_DECLINED, now);

        assertThat(event.status()).isEqualTo(CANCELLED);
        assertThat(event.cancelReason()).isEqualTo(CancelReason.PAYMENT_DECLINED);
    }

    @Test
    void kitchenRejectionWaitsForTheRefund() {
        var order = newOrder();
        order.moveTo(PAID, now);

        assertThat(order.cancel(CancelReason.KITCHEN_REJECTED, now).status()).isEqualTo(REFUND_PENDING);
        assertThat(order.moveTo(CANCELLED, now).cancelReason()).isEqualTo(CancelReason.KITCHEN_REJECTED);
    }

    @Test
    void finalStatesAreFinal() {
        for (OrderStatus from : List.of(DELIVERED, CANCELLED)) {
            for (OrderStatus to : OrderStatus.values()) {
                assertThat(OrderStateMachine.canMove(from, to)).as("%s → %s", from, to).isFalse();
            }
        }
    }
}
