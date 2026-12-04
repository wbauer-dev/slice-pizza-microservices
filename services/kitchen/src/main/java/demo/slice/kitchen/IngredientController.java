package demo.slice.kitchen;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/kitchen/ingredients")
class IngredientController {

    private final IngredientRepository ingredients;
    private final Stock stock;

    IngredientController(IngredientRepository ingredients, Stock stock) {
        this.ingredients = ingredients;
        this.stock = stock;
    }

    @GetMapping
    List<IngredientView> list() {
        return ingredients.findAllByOrderByNameAsc().stream().map(IngredientView::of).toList();
    }

    @PutMapping("/{name}")
    IngredientView set(@PathVariable String name, @Valid @RequestBody Availability body) {
        return IngredientView.of(stock.set(name, body.available()));
    }

    record Availability(@NotNull Boolean available) {
    }

    record IngredientView(String name, boolean available, Instant changedAt) {

        static IngredientView of(Ingredient i) {
            return new IngredientView(i.getName(), i.isAvailable(), i.getChangedAt());
        }
    }
}
