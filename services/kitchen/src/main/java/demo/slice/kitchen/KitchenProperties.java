package demo.slice.kitchen;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param ovens          orders baking in parallel; further tickets wait as QUEUED
 * @param bakeTime       base bake time per order
 * @param perExtraPizza  added for every pizza beyond the first
 */
@ConfigurationProperties("slice.kitchen")
public record KitchenProperties(
        @DefaultValue("3") int ovens,
        @DefaultValue("20s") Duration bakeTime,
        @DefaultValue("2s") Duration perExtraPizza) {
}
