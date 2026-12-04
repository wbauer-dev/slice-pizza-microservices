package demo.slice.notification;

import static org.assertj.core.api.Assertions.assertThat;

import demo.slice.contracts.Event.DeliveryPosition;
import demo.slice.contracts.Event.IngredientStockChanged;
import demo.slice.contracts.Event.KitchenStarted;
import demo.slice.contracts.Event.OrderStatusChanged;
import demo.slice.contracts.Event.PaymentAuthorized;
import demo.slice.contracts.OrderStatus;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AudienceTests {

    private final UUID order = UUID.randomUUID();

    @Test
    void customersSeeOnlyTheirOwnOrderEvents() {
        var mine = new OrderStatusChanged(order, "anna", OrderStatus.PAID, OrderStatus.PAYMENT_PENDING, null, Instant.now());

        assertThat(Audience.forCustomer(mine, "anna")).isTrue();
        assertThat(Audience.forCustomer(mine, "ben")).isFalse();
        assertThat(Audience.forCustomer(new DeliveryPosition(order, "c1", "anna", 48.2, 16.3, 60), "anna")).isTrue();
    }

    @Test
    void internalEventsAreNotForCustomers() {
        assertThat(Audience.forCustomer(new PaymentAuthorized(order, UUID.randomUUID()), "anna")).isFalse();
        assertThat(Audience.forCustomer(new KitchenStarted(order, 1), "anna")).isFalse();
        // a courier on the way back to the pizzeria belongs to nobody
        assertThat(Audience.forCustomer(new DeliveryPosition(null, "c1", null, 48.2, 16.3, 0), "anna")).isFalse();
    }

    @Test
    void kitchenSeesKitchenEventsButNotPayments() {
        assertThat(Audience.forKitchen(new KitchenStarted(order, 2))).isTrue();
        assertThat(Audience.forKitchen(new IngredientStockChanged("basil", false, Instant.now()))).isTrue();
        assertThat(Audience.forCustomer(new IngredientStockChanged("basil", false, Instant.now()), "anna")).isFalse();
        assertThat(Audience.forKitchen(new PaymentAuthorized(order, UUID.randomUUID()))).isFalse();
    }
}
