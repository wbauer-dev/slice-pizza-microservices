package demo.slice.kitchen;

import demo.slice.contracts.OrderItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A kitchen ticket: one order on its way through the ovens. */
@Entity
public class Ticket {

    enum Status { QUEUED, BAKING, READY, PICKED_UP, REJECTED }

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private UUID orderId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private List<OrderItem> items;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    private Integer oven;

    private long bakeMillis;

    @Column(nullable = false)
    private Instant receivedAt;

    private Instant startedAt;

    private Instant readyAt;

    private Instant pickedUpAt;

    @JdbcTypeCode(SqlTypes.ARRAY)
    private List<String> missingIngredients;

    private Instant rejectedAt;

    @Version
    private long version;

    protected Ticket() {
    }

    static Ticket queue(UUID orderId, List<OrderItem> items, Duration bakeTime, Instant now) {
        var ticket = new Ticket();
        ticket.id = UUID.randomUUID();
        ticket.orderId = orderId;
        ticket.items = items;
        ticket.status = Status.QUEUED;
        ticket.bakeMillis = bakeTime.toMillis();
        ticket.receivedAt = now;
        return ticket;
    }

    void startBaking(int oven, Instant now) {
        this.status = Status.BAKING;
        this.oven = oven;
        this.startedAt = now;
    }

    boolean isDone(Instant now) {
        return status == Status.BAKING && !now.isBefore(startedAt.plusMillis(bakeMillis));
    }

    void ready(Instant now) {
        this.status = Status.READY;
        this.readyAt = now;
    }

    /** Compensation trigger: the kitchen cannot make this order (any more). */
    void reject(List<String> missing, Instant now) {
        this.status = Status.REJECTED;
        this.missingIngredients = List.copyOf(missing);
        this.rejectedAt = now;
    }

    boolean pickUp(Instant now) {
        if (status != Status.READY) {
            return false;
        }
        this.status = Status.PICKED_UP;
        this.pickedUpAt = now;
        return true;
    }

    int pizzaCount() {
        return items.stream().mapToInt(OrderItem::quantity).sum();
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public List<OrderItem> getItems() {
        return items;
    }

    public Status getStatus() {
        return status;
    }

    public Integer getOven() {
        return oven;
    }

    public long getBakeMillis() {
        return bakeMillis;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getReadyAt() {
        return readyAt;
    }

    public Instant getPickedUpAt() {
        return pickedUpAt;
    }

    public List<String> getMissingIngredients() {
        return missingIngredients;
    }

    public Instant getRejectedAt() {
        return rejectedAt;
    }
}
