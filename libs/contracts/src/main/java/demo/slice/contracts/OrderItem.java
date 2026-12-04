package demo.slice.contracts;

import java.util.List;
import java.util.Map;

/** One line of an order as the kitchen needs it: bilingual name snapshot plus toppings. */
public record OrderItem(String pizzaId, Map<String, String> name, List<String> toppings, int quantity) {
}
