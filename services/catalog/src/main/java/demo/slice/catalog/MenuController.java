package demo.slice.catalog;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/menu")
class MenuController {

    static final URI PIZZA_NOT_FOUND = URI.create("urn:slice:catalog:pizza-not-found");

    private final PizzaRepository pizzas;

    MenuController(PizzaRepository pizzas) {
        this.pizzas = pizzas;
    }

    /** The whole menu, or only the given pizzas (used by the order service for its price snapshot). */
    @GetMapping
    List<PizzaDto> menu(@RequestParam(required = false) List<String> ids) {
        var result = (ids == null || ids.isEmpty())
                ? pizzas.findAllByOrderBySortOrderAsc()
                : pizzas.findAllByIdInOrderBySortOrderAsc(ids);
        return result.stream().map(PizzaDto::from).toList();
    }

    @GetMapping("/{id}")
    PizzaDto pizza(@PathVariable String id) {
        return pizzas.findById(id).map(PizzaDto::from).orElseThrow(() -> notFound(id));
    }

    private static ErrorResponseException notFound(String id) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No pizza with id '" + id + "'");
        problem.setType(PIZZA_NOT_FOUND);
        problem.setTitle("Pizza not found");
        return new ErrorResponseException(HttpStatus.NOT_FOUND, problem, null);
    }

    record PizzaDto(
            String id,
            Map<String, String> name,
            Map<String, String> description,
            int priceCents,
            List<String> toppings,
            List<String> tags,
            boolean available) {

        static PizzaDto from(Pizza p) {
            return new PizzaDto(p.getId(), p.getName(), p.getDescription(), p.getPriceCents(),
                    p.getToppings(), p.getTags(), p.isAvailable());
        }
    }
}
