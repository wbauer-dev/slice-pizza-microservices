package demo.slice.order;

import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** RFC 9457 errors with stable type URIs; the frontend translates them by type. */
final class OrderProblems {

    private OrderProblems() {
    }

    static ErrorResponseException catalogUnavailable(Throwable cause) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "catalog-unavailable", "Catalog unavailable",
                "The menu cannot be checked right now. Please try again in a moment.", cause);
    }

    static ErrorResponseException pizzaUnavailable(String pizzaId) {
        var e = problem(HttpStatus.UNPROCESSABLE_CONTENT, "pizza-unavailable", "Pizza unavailable",
                "Pizza '" + pizzaId + "' is not on the menu or sold out.", null);
        e.getBody().setProperty("pizzaId", pizzaId);
        return e;
    }

    static ErrorResponseException notFound(UUID orderId) {
        return problem(HttpStatus.NOT_FOUND, "order-not-found", "Order not found", "No order " + orderId, null);
    }

    private static ErrorResponseException problem(HttpStatus status, String type, String title, String detail, Throwable cause) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:slice:order:" + type));
        problem.setTitle(title);
        return new ErrorResponseException(status, problem, cause);
    }
}
