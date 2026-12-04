package demo.slice.order;

import demo.slice.contracts.Address;
import demo.slice.contracts.CancelReason;
import demo.slice.contracts.Event.OrderStatusChanged;
import demo.slice.contracts.OrderItem;
import demo.slice.contracts.OrderStatus;
import demo.slice.contracts.PaymentMethod;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The order aggregate. Status changes go through {@link #moveTo}, which enforces the state machine and
 * records the timeline; callers publish {@link OrderStatusChanged} for every successful move.
 */
@Entity
@Table(name = "customer_order")
public class Order {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String customerId;

    @Column(nullable = false)
    private String customerName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Enumerated(EnumType.STRING)
    private CancelReason cancelReason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentMethod paymentMethod;

    private int totalCents;

    @Column(nullable = false)
    private String addressLabel;

    private double addressLat;

    private double addressLng;

    private String courierName;

    /** Why the kitchen rejected the order (compensation), e.g. ["mozzarella"]. */
    @JdbcTypeCode(SqlTypes.ARRAY)
    private List<String> missingIngredients;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    @ElementCollection
    @CollectionTable(name = "order_line", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_no")
    private List<OrderLine> lines = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "order_status_change", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "seq")
    private List<StatusChange> history = new ArrayList<>();

    protected Order() {
    }

    static Order place(String customerId, String customerName, List<OrderLine> lines, Address address,
            PaymentMethod paymentMethod, Instant now) {
        var order = new Order();
        order.id = UUID.randomUUID();
        order.customerId = customerId;
        order.customerName = customerName;
        order.lines.addAll(lines);
        order.totalCents = lines.stream().mapToInt(OrderLine::totalCents).sum();
        order.addressLabel = address.label();
        order.addressLat = address.lat();
        order.addressLng = address.lng();
        order.paymentMethod = paymentMethod;
        order.status = OrderStatus.PAYMENT_PENDING;
        order.createdAt = now;
        order.updatedAt = now;
        order.history.add(new StatusChange(OrderStatus.PAYMENT_PENDING, now));
        return order;
    }

    /** @return the event to publish, or {@code null} if the transition is not allowed (late/duplicate event). */
    OrderStatusChanged moveTo(OrderStatus target, Instant now) {
        if (!OrderStateMachine.canMove(status, target)) {
            return null;
        }
        OrderStatus previous = status;
        status = target;
        updatedAt = now;
        history.add(new StatusChange(target, now));
        return new OrderStatusChanged(id, customerId, target, previous, cancelReason, now);
    }

    OrderStatusChanged cancel(CancelReason reason, Instant now) {
        OrderStatus target = reason == CancelReason.KITCHEN_REJECTED ? OrderStatus.REFUND_PENDING : OrderStatus.CANCELLED;
        if (!OrderStateMachine.canMove(status, target)) {
            return null;
        }
        cancelReason = reason;
        return moveTo(target, now);
    }

    /** The kitchen cannot make it: wait for the refund, then the order is cancelled. */
    OrderStatusChanged kitchenRejected(List<String> missing, Instant now) {
        var changed = cancel(CancelReason.KITCHEN_REJECTED, now);
        if (changed != null) {
            missingIngredients = missing == null ? List.of() : List.copyOf(missing);
        }
        return changed;
    }

    OrderStatusChanged placedEvent() {
        return new OrderStatusChanged(id, customerId, status, null, null, createdAt);
    }

    void assignCourier(String courierName) {
        this.courierName = courierName;
    }

    List<OrderItem> kitchenItems() {
        return lines.stream()
                .map(l -> new OrderItem(l.getPizzaId(), l.getName(), l.getToppings(), l.getQuantity()))
                .toList();
    }

    Address address() {
        return new Address(addressLabel, addressLat, addressLng);
    }

    public UUID getId() {
        return id;
    }

    public String getCustomerId() {
        return customerId;
    }

    public String getCustomerName() {
        return customerName;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public CancelReason getCancelReason() {
        return cancelReason;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public int getTotalCents() {
        return totalCents;
    }

    public String getCourierName() {
        return courierName;
    }

    public List<String> getMissingIngredients() {
        return missingIngredients;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<OrderLine> getLines() {
        return lines;
    }

    public List<StatusChange> getHistory() {
        return history;
    }
}
