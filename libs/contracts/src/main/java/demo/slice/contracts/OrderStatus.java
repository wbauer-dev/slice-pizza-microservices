package demo.slice.contracts;

public enum OrderStatus {
    PAYMENT_PENDING,
    PAID,
    PREPARING,
    BAKED,
    OUT_FOR_DELIVERY,
    DELIVERED,
    REFUND_PENDING,
    CANCELLED;

    public boolean isFinal() {
        return this == DELIVERED || this == CANCELLED;
    }
}
