package demo.slice.catalog;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface IngredientStatusRepository extends JpaRepository<IngredientStatus, String> {

    List<IngredientStatus> findByAvailableFalse();
}
