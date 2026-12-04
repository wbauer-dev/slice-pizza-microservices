package demo.slice.payment;

import demo.slice.contracts.PaymentMethod;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.UUID;

@Entity
public class Payment {

    enum Status { AUTHORIZED, DECLINED, REFUNDED }

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private UUID orderId;

    private int amountCents;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentMethod method;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    private String declineReason;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Payment() {
    }

    static Payment authorized(UUID orderId, int amountCents, PaymentMethod method, Instant now) {
        return create(orderId, amountCents, method, Status.AUTHORIZED, null, now);
    }

    static Payment declined(UUID orderId, int amountCents, PaymentMethod method, String reason, Instant now) {
        return create(orderId, amountCents, method, Status.DECLINED, reason, now);
    }

    private static Payment create(UUID orderId, int amountCents, PaymentMethod method, Status status, String reason, Instant now) {
        var payment = new Payment();
        payment.id = UUID.randomUUID();
        payment.orderId = orderId;
        payment.amountCents = amountCents;
        payment.method = method;
        payment.status = status;
        payment.declineReason = reason;
        payment.createdAt = now;
        payment.updatedAt = now;
        return payment;
    }

    boolean refund(Instant now) {
        if (status != Status.AUTHORIZED) {
            return false;
        }
        status = Status.REFUNDED;
        updatedAt = now;
        return true;
    }

    public UUID getId() {
        return id;
    }

    public Status getStatus() {
        return status;
    }

    public String getDeclineReason() {
        return declineReason;
    }
}
