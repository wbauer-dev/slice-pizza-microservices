package demo.slice.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.List;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A pizza on the menu. Translatable fields are stored as JSONB maps keyed by language ("de", "en").
 * Toppings use a fixed vocabulary that the frontend turns into an SVG illustration and the kitchen
 * checks against its ingredient stock.
 */
@Entity
@Table(name = "pizza")
public class Pizza {

    @Id
    private String id;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> name;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> description;

    @Column(nullable = false)
    private int priceCents;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false)
    private List<String> toppings;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false)
    private List<String> tags;

    private boolean available;

    private int sortOrder;

    protected Pizza() {
        // for JPA
    }

    public String getId() {
        return id;
    }

    public Map<String, String> getName() {
        return name;
    }

    public Map<String, String> getDescription() {
        return description;
    }

    public int getPriceCents() {
        return priceCents;
    }

    public List<String> getToppings() {
        return toppings;
    }

    public List<String> getTags() {
        return tags;
    }

    public boolean isAvailable() {
        return available;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
