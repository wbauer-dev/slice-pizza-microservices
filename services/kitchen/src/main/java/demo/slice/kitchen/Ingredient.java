package demo.slice.kitchen;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Instant;

/** Kitchen stock, simplified to "have it / ran out". Names are the topping vocabulary of the catalog. */
@Entity
public class Ingredient {

    @Id
    private String name;

    private boolean available;

    @Column(nullable = false)
    private Instant changedAt;

    protected Ingredient() {
    }

    /** @return {@code true} if this actually changed something. */
    boolean setAvailable(boolean available, Instant now) {
        if (this.available == available) {
            return false;
        }
        this.available = available;
        this.changedAt = now;
        return true;
    }

    public String getName() {
        return name;
    }

    public boolean isAvailable() {
        return available;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
