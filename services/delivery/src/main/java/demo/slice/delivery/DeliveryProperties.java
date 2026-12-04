package demo.slice.delivery;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param couriers   size of the courier pool
 * @param speedKmh   realistic city speed of a courier
 * @param timeLapse  how much faster than real time the trips run (a 7-minute ride becomes ~1 minute);
 *                   multiplied with slice.simulation.speed
 * @param handover   time at the pizzeria between assignment and pick-up
 * @param pizzeria   where couriers start and return to
 * @param names      courier names, used in order
 */
@ConfigurationProperties("slice.delivery")
public record DeliveryProperties(
        @DefaultValue("3") int couriers,
        @DefaultValue("25") double speedKmh,
        @DefaultValue("8") double timeLapse,
        @DefaultValue("3s") Duration handover,
        @DefaultValue Pizzeria pizzeria,
        @DefaultValue({"Luca", "Mia", "Jonas", "Emma", "Noah", "Lena"}) List<String> names) {

    public record Pizzeria(@DefaultValue("48.2082") double lat, @DefaultValue("16.3738") double lng) {

        GeoPoint location() {
            return new GeoPoint(lat, lng);
        }
    }
}
