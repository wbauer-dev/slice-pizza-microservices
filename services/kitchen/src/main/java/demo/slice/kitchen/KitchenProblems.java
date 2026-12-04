package demo.slice.kitchen;

import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

final class KitchenProblems {

    private KitchenProblems() {
    }

    static ErrorResponseException unknownIngredient(String name) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No ingredient '" + name + "'");
        problem.setType(URI.create("urn:slice:kitchen:unknown-ingredient"));
        problem.setTitle("Unknown ingredient");
        return new ErrorResponseException(HttpStatus.NOT_FOUND, problem, null);
    }
}
