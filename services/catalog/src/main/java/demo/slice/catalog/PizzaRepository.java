package demo.slice.catalog;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface PizzaRepository extends JpaRepository<Pizza, String> {

    List<Pizza> findAllByOrderBySortOrderAsc();

    List<Pizza> findAllByIdInOrderBySortOrderAsc(Collection<String> ids);
}
