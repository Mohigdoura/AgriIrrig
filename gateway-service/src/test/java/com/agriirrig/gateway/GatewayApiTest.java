package com.agriirrig.gateway;

import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayApiTest {

    private static final HttpServer PARCELS = startUpstream("/api/parcels", exchange -> {
        assertThat(exchange.getRequestURI().getPath()).isEqualTo("/api/parcels/42");
        assertThat(exchange.getRequestMethod()).isEqualTo("GET");
        byte[] body = "{\"id\":42,\"name\":\"Parcelle nord\"}".getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    });
    private static final HttpServer IRRIGATION = startUpstream("/api/recommendations", exchange -> {
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        assertThat(exchange.getRequestURI().getPath()).isEqualTo("/api/recommendations");
        if (exchange.getRequestMethod().equals("POST")) {
            assertThat(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8))
                    .isEqualTo("{\"parcelId\":42}");
            byte[] body = "{\"id\":7,\"parcelId\":42}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Location", "/api/recommendations/7");
            exchange.sendResponseHeaders(201, body.length);
            exchange.getResponseBody().write(body);
        } else {
            assertThat(exchange.getRequestMethod()).isEqualTo("GET");
            assertThat(exchange.getRequestURI().getQuery()).isEqualTo("parcelId=42");
            byte[] body = "[{\"id\":7,\"parcelId\":42}]".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
        }
        exchange.close();
    });

    @LocalServerPort
    private int port;

    private WebTestClient client;

    @DynamicPropertySource
    static void upstreamUrls(DynamicPropertyRegistry registry) {
        registry.add("gateway.upstreams.parcel-base-url", () -> "http://127.0.0.1:" + PARCELS.getAddress().getPort());
        registry.add("gateway.upstreams.irrigation-base-url",
                () -> "http://127.0.0.1:" + IRRIGATION.getAddress().getPort());
    }

    @BeforeEach
    void connect() {
        client = WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
    }

    @AfterAll
    static void stopUpstreams() {
        PARCELS.stop(0);
        IRRIGATION.stop(0);
    }

    @Test
    void servesTheFrenchUi() {
        client.get().uri("/").accept(MediaType.TEXT_HTML).exchange()
                .expectStatus().isOk().expectHeader().contentTypeCompatibleWith(MediaType.TEXT_HTML)
                .expectBody(String.class).value(html -> assertThat(html).contains("lang=\"fr\"", "app.js", "styles.css"));
        client.get().uri("/app.js").exchange().expectStatus().isOk();
        client.get().uri("/styles.css").exchange().expectStatus().isOk();
    }

    @Test
    void forwardsParcelResourcePath() {
        client.get().uri("/api/parcels/42").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.name").isEqualTo("Parcelle nord");
    }

    @Test
    void forwardsRecommendationBodyLocationAndHistoryQuery() {
        client.post().uri("/api/recommendations").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"parcelId\":42}").exchange().expectStatus().isCreated()
                .expectHeader().valueEquals("Location", "/api/recommendations/7")
                .expectBody().jsonPath("$.id").isEqualTo(7);
        client.get().uri("/api/recommendations?parcelId=42").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$[0].parcelId").isEqualTo(42);
    }

    private static HttpServer startUpstream(String path, HttpHandler handler) {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext(path, handler);
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException("Could not start test upstream", e);
        }
    }
}
