package demo.slice.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Regression test: the browser's session cookie must never reach a service, and a service must never be
 * able to set (or delete) cookies in the browser.
 */
@SpringBootTest(properties = {
        "management.tracing.export.enabled=false",
        "management.otlp.metrics.export.enabled=false"
})
@AutoConfigureWebTestClient
class DownstreamIsolationTests {

    static final AtomicReference<String> cookieSeenDownstream = new AtomicReference<>();
    static final HttpServer downstream = startDownstream();

    @Autowired
    WebTestClient client;

    @DynamicPropertySource
    static void routeCatalogToFakeService(DynamicPropertyRegistry registry) {
        registry.add("CATALOG_URL", () -> "http://localhost:" + downstream.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        downstream.stop(0);
    }

    @Test
    void cookiesStayBetweenBrowserAndGateway() {
        client.get().uri("/api/menu")
                .cookie("XSRF-TOKEN", "browser-token")
                .cookie("theme", "dark")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().doesNotExist("Set-Cookie"); // the fake service tried to expire SESSION

        assertThat(cookieSeenDownstream.get()).isEqualTo("<none>");
    }

    /** A fake service that records the Cookie header and tries to expire the session cookie, like WebFlux does. */
    private static HttpServer startDownstream() {
        try {
            var server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                String cookie = exchange.getRequestHeaders().getFirst("Cookie");
                cookieSeenDownstream.set(cookie == null ? "<none>" : cookie);
                exchange.getResponseHeaders().add("Set-Cookie", "SESSION=; Max-Age=0; Path=/");
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                byte[] body = "[]".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
