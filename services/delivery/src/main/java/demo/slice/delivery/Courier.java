package demo.slice.delivery;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A courier. While moving, the position is derived from the route, its start time and its duration, so the
 * simulation survives a restart of the service.
 */
@Entity
public class Courier {

    enum Status { IDLE, ASSIGNED, DELIVERING, RETURNING }

    @Id
    private String id;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    private double lat;

    private double lng;

    private UUID deliveryId;

    private Instant assignedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<GeoPoint> route;

    private Instant routeStartedAt;

    private long routeMillis;

    protected Courier() {
    }

    Courier(String id, String name, GeoPoint home) {
        this.id = id;
        this.name = name;
        this.status = Status.IDLE;
        this.lat = home.lat();
        this.lng = home.lng();
    }

    void assign(UUID deliveryId, Instant now) {
        this.status = Status.ASSIGNED;
        this.deliveryId = deliveryId;
        this.assignedAt = now;
    }

    void startRoute(Status moving, Route route, Duration duration, Instant now) {
        this.status = moving;
        this.route = route.points();
        this.routeStartedAt = now;
        this.routeMillis = Math.max(1, duration.toMillis());
    }

    /** Moves along the route; @return {@code true} when the end is reached. */
    boolean advance(Instant now) {
        double progress = (double) Duration.between(routeStartedAt, now).toMillis() / routeMillis;
        GeoPoint position = new Route(route).at(progress);
        this.lat = position.lat();
        this.lng = position.lng();
        return progress >= 1;
    }

    int remainingSeconds(Instant now) {
        if (routeStartedAt == null) {
            return 0; // not moving
        }
        long left = routeStartedAt.toEpochMilli() + routeMillis - now.toEpochMilli();
        return (int) Math.max(0, Math.ceil(left / 1000.0));
    }

    void arrivedHome(GeoPoint home) {
        this.status = Status.IDLE;
        this.deliveryId = null;
        this.assignedAt = null;
        this.route = null;
        this.routeStartedAt = null;
        this.lat = home.lat();
        this.lng = home.lng();
    }

    Route currentRoute() {
        return route == null ? null : new Route(route);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Status getStatus() {
        return status;
    }

    public GeoPoint position() {
        return new GeoPoint(lat, lng);
    }

    public UUID getDeliveryId() {
        return deliveryId;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }
}
