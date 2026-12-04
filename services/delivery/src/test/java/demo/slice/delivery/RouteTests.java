package demo.slice.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class RouteTests {

    private final GeoPoint pizzeria = new GeoPoint(48.2082, 16.3738);
    private final GeoPoint mariahilf = new GeoPoint(48.1965, 16.343);

    @Test
    void lShapedRouteIsLongerThanTheBeeLine() {
        var route = Route.between(pizzeria, mariahilf, 0);
        double beeLine = pizzeria.distanceTo(mariahilf);

        assertThat(beeLine).isCloseTo(2650, within(100.0)); // Stephansplatz → Mariahilfer Straße
        assertThat(route.lengthMeters()).isGreaterThan(beeLine).isLessThan(beeLine * 1.5);
    }

    @Test
    void positionsFollowTheRoute() {
        var route = Route.between(pizzeria, mariahilf, 1);

        assertThat(route.at(0)).isEqualTo(pizzeria);
        assertThat(route.at(1)).isEqualTo(mariahilf);
        assertThat(route.at(2)).as("clamped").isEqualTo(mariahilf);
        double half = route.lengthMeters() / 2;
        assertThat(pizzeria.distanceTo(route.at(0.5)) + 0).isLessThanOrEqualTo(half + 1);
        assertThat(route.reversed().at(0)).isEqualTo(mariahilf);
    }
}
