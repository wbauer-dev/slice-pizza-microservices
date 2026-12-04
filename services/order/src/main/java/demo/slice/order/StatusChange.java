package demo.slice.order;

import demo.slice.contracts.OrderStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;

/** One entry of the order's timeline, shown on the tracking page. */
@Embeddable
public class StatusChange {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Column(nullable = false)
    private Instant at;

    protected StatusChange() {
    }

    StatusChange(OrderStatus status, Instant at) {
        this.status = status;
        this.at = at;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public Instant getAt() {
        return at;
    }
}
