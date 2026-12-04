package demo.slice.delivery;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.UUID;

/** One order to bring to one address. */
@Entity
public class Delivery {

    enum Status { WAITING, ASSIGNED, ON_THE_WAY, DELIVERED }

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private UUID orderId;

    @Column(nullable = false)
    private String customerId;

    @Column(nullable = false)
    private String customerName;

    @Column(nullable = false)
    private String addressLabel;

    private double lat;

    private double lng;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    private String courierId;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant pickedUpAt;

    private Instant deliveredAt;

    protected Delivery() {
    }

    Delivery(UUID orderId, String customerId, String customerName, String addressLabel, GeoPoint destination, Instant now) {
        this.id = UUID.randomUUID();
        this.orderId = orderId;
        this.customerId = customerId;
        this.customerName = customerName;
        this.addressLabel = addressLabel;
        this.lat = destination.lat();
        this.lng = destination.lng();
        this.status = Status.WAITING;
        this.createdAt = now;
    }

    void assignTo(String courierId) {
        this.status = Status.ASSIGNED;
        this.courierId = courierId;
    }

    void pickedUp(Instant now) {
        this.status = Status.ON_THE_WAY;
        this.pickedUpAt = now;
    }

    void delivered(Instant now) {
        this.status = Status.DELIVERED;
        this.deliveredAt = now;
    }

    GeoPoint destination() {
        return new GeoPoint(lat, lng);
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public String getCustomerId() {
        return customerId;
    }

    public String getAddressLabel() {
        return addressLabel;
    }

    public Status getStatus() {
        return status;
    }

    public String getCourierId() {
        return courierId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }
}
