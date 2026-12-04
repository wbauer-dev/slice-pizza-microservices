package demo.slice.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Runtime configuration for the SPA (which is a static build): set MAP_TILE_URL in docker-compose to use a
 * tile server your network allows, or "none" for the offline map. Public, no secrets.
 */
@RestController
class FrontendConfigController {

    static final String OSM_TILES = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
    static final String OSM_ATTRIBUTION = "&copy; <a href=\"https://www.openstreetmap.org/copyright\">OpenStreetMap</a>";

    private final MapConfig map;

    FrontendConfigController(@Value("${slice.frontend.map.tile-url:}") String tileUrl,
            @Value("${slice.frontend.map.attribution:}") String attribution) {
        boolean custom = tileUrl != null && !tileUrl.isBlank();
        this.map = new MapConfig(
                custom ? tileUrl.trim() : OSM_TILES,
                custom ? (attribution == null ? "" : attribution) : OSM_ATTRIBUTION);
    }

    @GetMapping("/api/config")
    FrontendConfig config() {
        return new FrontendConfig(map);
    }

    /** @param tileUrl Leaflet URL template, or "none" for the offline map */
    record MapConfig(String tileUrl, String attribution) {
    }

    record FrontendConfig(MapConfig map) {
    }
}
