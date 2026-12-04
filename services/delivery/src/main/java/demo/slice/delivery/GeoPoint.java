package demo.slice.delivery;

/** A WGS84 coordinate. */
public record GeoPoint(double lat, double lng) {

    private static final double EARTH_RADIUS_M = 6_371_000;

    /** Great-circle distance in meters (haversine); plenty precise for a city. */
    double distanceTo(GeoPoint other) {
        double dLat = Math.toRadians(other.lat - lat);
        double dLng = Math.toRadians(other.lng - lng);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(other.lat)) * Math.pow(Math.sin(dLng / 2), 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(a));
    }

    GeoPoint towards(GeoPoint other, double fraction) {
        return new GeoPoint(lat + (other.lat - lat) * fraction, lng + (other.lng - lng) * fraction);
    }
}
