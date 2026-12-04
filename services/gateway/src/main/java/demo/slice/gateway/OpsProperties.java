package demo.slice.gateway;

import java.net.URI;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param health service name → health URL, probed in this order
 */
@ConfigurationProperties("slice.ops")
public record OpsProperties(Rabbitmq rabbitmq, Map<String, URI> health) {

    public record Rabbitmq(URI url, String username, String password) {
    }
}
