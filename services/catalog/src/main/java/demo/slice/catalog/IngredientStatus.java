package demo.slice.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Instant;

/**
 * The catalog's copy of the kitchen's stock, kept up to date by kitchen.stock.changed events
 * (eventual consistency: the kitchen is the source of truth).
 */
@Entity
public class IngredientStatus {

    @Id
    private String name;

    private boolean available;

    @Column(nullable = false)
    private Instant changedAt;

    protected IngredientStatus() {
    }

    IngredientStatus(String name, boolean available, Instant changedAt) {
        this.name = name;
        this.available = available;
        this.changedAt = changedAt;
    }

    /** Applies a change unless it is older than what we already know (redelivery, reordering). */
    boolean apply(boolean available, Instant changedAt) {
        if (!changedAt.isAfter(this.changedAt)) {
            return false;
        }
        this.available = available;
        this.changedAt = changedAt;
        return true;
    }

    public String getName() {
        return name;
    }

    public boolean isAvailable() {
        return available;
    }
}
