package demo.slice.order;

import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** HTTP interface client for the catalog service; base URL and timeouts come from spring.http.serviceclient.catalog. */
@HttpExchange("/api/menu")
interface CatalogClient {

    @GetExchange
    List<CatalogPizza> pizzas(@RequestParam("ids") List<String> ids);

    record CatalogPizza(String id, Map<String, String> name, int priceCents, List<String> toppings, boolean available) {
    }
}
