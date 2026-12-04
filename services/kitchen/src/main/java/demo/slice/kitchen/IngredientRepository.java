package demo.slice.kitchen;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface IngredientRepository extends JpaRepository<Ingredient, String> {

    List<Ingredient> findAllByOrderByNameAsc();

    List<Ingredient> findByAvailableFalse();
}
