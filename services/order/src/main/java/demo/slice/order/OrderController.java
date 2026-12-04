package demo.slice.order;

import demo.slice.contracts.Address;
import demo.slice.contracts.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
class OrderController {

    private final OrderService service;

    OrderController(OrderService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<OrderView> place(@Valid @RequestBody PlaceOrderRequest request, @AuthenticationPrincipal Jwt jwt) {
        var a = request.address();
        var order = service.place(jwt.getSubject(), displayName(jwt), OrderService.quantities(request.items()),
                new Address(a.label(), a.lat(), a.lng()), request.paymentMethod());
        return ResponseEntity.created(URI.create("/api/orders/" + order.id())).body(order);
    }

    @GetMapping
    List<OrderView> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "false") boolean all) {
        return service.list(jwt.getSubject(), all && isAdmin(jwt));
    }

    @GetMapping("/{id}")
    OrderView get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return service.get(id, jwt.getSubject(), isAdmin(jwt));
    }

    private static boolean isAdmin(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        return roles != null && roles.contains("admin");
    }

    private static String displayName(Jwt jwt) {
        String name = jwt.getClaimAsString("name");
        return name != null && !name.isBlank() ? name : jwt.getClaimAsString("preferred_username");
    }

    record PlaceOrderRequest(
            @NotEmpty @Size(max = 20) List<@Valid Line> items,
            @NotNull @Valid AddressRequest address,
            @NotNull PaymentMethod paymentMethod) {

        record Line(@NotBlank String pizzaId, @Min(1) @Max(10) int quantity) {
        }

        record AddressRequest(
                @NotBlank @Size(max = 200) String label,
                @DecimalMin("-90") @DecimalMax("90") double lat,
                @DecimalMin("-180") @DecimalMax("180") double lng) {
        }
    }
}
