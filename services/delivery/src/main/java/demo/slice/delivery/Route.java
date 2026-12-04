package demo.slice.delivery;

import java.util.List;

/**
 * A route as a polyline. No routing engine: an L-shaped path (first along one axis, then the other) looks
 * street-like enough on a city map and needs no extra container.
 */
public record Route(List<GeoPoint> points) {

    /** Which axis goes first is derived from a seed, so different orders take different-looking paths. */
    static Route between(GeoPoint from, GeoPoint to, long seed) {
        GeoPoint corner = (seed & 1) == 0 ? new GeoPoint(from.lat(), to.lng()) : new GeoPoint(to.lat(), from.lng());
        return new Route(List.of(from, corner, to));
    }

    Route reversed() {
        return new Route(points.reversed());
    }

    double lengthMeters() {
        double length = 0;
        for (int i = 1; i < points.size(); i++) {
            length += points.get(i - 1).distanceTo(points.get(i));
        }
        return length;
    }

    /** The point after {@code fraction} (0..1) of the total length. */
    GeoPoint at(double fraction) {
        double target = Math.clamp(fraction, 0, 1) * lengthMeters();
        for (int i = 1; i < points.size(); i++) {
            GeoPoint a = points.get(i - 1);
            GeoPoint b = points.get(i);
            double segment = a.distanceTo(b);
            if (target <= segment || i == points.size() - 1) {
                return segment == 0 ? b : a.towards(b, Math.min(1, target / segment));
            }
            target -= segment;
        }
        return points.getLast();
    }

    GeoPoint end() {
        return points.getLast();
    }
}
