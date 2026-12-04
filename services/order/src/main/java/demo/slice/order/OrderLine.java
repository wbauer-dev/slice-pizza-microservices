package demo.slice.order;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.List;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A line with the price and name snapshot taken from the catalog when the order was placed. */
@Embeddable
public class OrderLine {

    @Column(nullable = false)
    private String pizzaId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> name;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false)
    private List<String> toppings;

    private int unitPriceCents;

    private int quantity;

    protected OrderLine() {
    }

    OrderLine(String pizzaId, Map<String, String> name, List<String> toppings, int unitPriceCents, int quantity) {
        this.pizzaId = pizzaId;
        this.name = name;
        this.toppings = toppings;
        this.unitPriceCents = unitPriceCents;
        this.quantity = quantity;
    }

    public String getPizzaId() {
        return pizzaId;
    }

    public Map<String, String> getName() {
        return name;
    }

    public List<String> getToppings() {
        return toppings;
    }

    public int getUnitPriceCents() {
        return unitPriceCents;
    }

    public int getQuantity() {
        return quantity;
    }

    int totalCents() {
        return unitPriceCents * quantity;
    }
}
