package com.agriirrig.irrigation;

import com.agriirrig.moisture.v1.GetLatestReadingRequest;
import com.agriirrig.moisture.v1.Reading;
import com.agriirrig.moisture.v1.SoilMoistureServiceGrpc;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.protobuf.Timestamp;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:recommendation-api")
@AutoConfigureMockMvc
class RecommendationApiTest {

    private static final String RECOMMENDATIONS = "/api/recommendations";
    private static final Upstreams UPSTREAMS = new Upstreams();

    private final MockMvc mvc;
    private final ObjectMapper mapper;

    @Autowired
    RecommendationApiTest(MockMvc mvc, ObjectMapper mapper) {
        this.mvc = mvc;
        this.mapper = mapper;
    }

    @DynamicPropertySource
    static void sources(DynamicPropertyRegistry registry) {
        registry.add("irrigation.upstreams.parcel-base-url", UPSTREAMS::httpUrl);
        registry.add("irrigation.upstreams.crop-soap-url", () -> UPSTREAMS.httpUrl() + "/ws");
        registry.add("irrigation.upstreams.soil-moisture-target", () -> "127.0.0.1:" + UPSTREAMS.grpc.getPort());
    }

    @AfterAll
    static void stopSources() {
        UPSTREAMS.grpc.shutdownNow();
        UPSTREAMS.http.stop(0);
    }

    @Test
    void savesDryAndThresholdDecisionsWithReadingSnapshots() throws Exception {
        UPSTREAMS.moisturePercent = 26.5;
        var dry = create(1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cropCode").value("TOMATO"))
                .andExpect(jsonPath("$.parcelAreaHectares").value(2.5))
                .andExpect(jsonPath("$.readingId").value(11))
                .andExpect(jsonPath("$.readingRecordedAt").value("2023-11-14T22:13:20.125Z"))
                .andExpect(jsonPath("$.moisturePercent").value(26.5))
                .andExpect(jsonPath("$.moistureThresholdPercent").value(30))
                .andExpect(jsonPath("$.dailyWaterRequirementMm").value(5.0))
                .andExpect(jsonPath("$.irrigate").value(true))
                .andExpect(jsonPath("$.recommendedLiters").value(125_000.0))
                .andExpect(jsonPath("$.explanation").value(containsString("below the 30% threshold")))
                .andReturn().getResponse();
        int dryId = mapper.readTree(dry.getContentAsString()).get("id").asInt();

        UPSTREAMS.moisturePercent = 30;
        var threshold = create(1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.readingId").value(12))
                .andExpect(jsonPath("$.moisturePercent").value(30.0))
                .andExpect(jsonPath("$.irrigate").value(false))
                .andExpect(jsonPath("$.recommendedLiters").value(0.0))
                .andExpect(jsonPath("$.explanation").value(containsString("No irrigation is recommended")))
                .andReturn().getResponse();
        int thresholdId = mapper.readTree(threshold.getContentAsString()).get("id").asInt();

        mvc.perform(get(dry.getHeader(HttpHeaders.LOCATION)))
                .andExpect(status().isOk())
                .andExpect(content().json(dry.getContentAsString()));
        mvc.perform(get(RECOMMENDATIONS).param("parcelId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(thresholdId))
                .andExpect(jsonPath("$[1].id").value(dryId));
    }

    @Test
    void rejectsUnavailableInputsWithoutSavingRecommendations() throws Exception {
        assertRejected(2, 422, "No moisture reading for parcel");
        assertRejected(3, 422, "Crop water requirement unavailable for UNKNOWN");
        assertRejected(4, 502, "Parcel service request failed");
        assertRejected(5, 404, "Parcel not found");
    }

    @Test
    void rejectsInvalidIdsAndReturnsNotFoundForMissingRecommendation() throws Exception {
        create(0).andExpect(status().isBadRequest());
        mvc.perform(get(RECOMMENDATIONS).param("parcelId", "-1")).andExpect(status().isBadRequest());
        mvc.perform(get(RECOMMENDATIONS + "/999")).andExpect(status().isNotFound());
    }

    private ResultActions create(long parcelId) throws Exception {
        return mvc.perform(post(RECOMMENDATIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"parcelId":%d}
                        """.formatted(parcelId)));
    }

    private void assertRejected(long parcelId, int expectedStatus, String detail) throws Exception {
        create(parcelId).andExpect(status().is(expectedStatus)).andExpect(jsonPath("$.detail").value(detail));
        mvc.perform(get(RECOMMENDATIONS).param("parcelId", Long.toString(parcelId)))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    private static class Upstreams {

        private final HttpServer http;
        private final Server grpc;
        private volatile double moisturePercent = 26.5;

        Upstreams() {
            try {
                http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
                http.createContext("/api/parcels/", Upstreams::parcel);
                http.createContext("/ws", Upstreams::crop);
                grpc = NettyServerBuilder.forAddress(new InetSocketAddress("127.0.0.1", 0))
                        .addService(new SoilMoistureServiceGrpc.SoilMoistureServiceImplBase() {
                            @Override
                            public void getLatestReading(GetLatestReadingRequest request,
                                                         StreamObserver<Reading> response) {
                                if (request.getParcelId() == 2) {
                                    response.onError(Status.NOT_FOUND.asRuntimeException());
                                    return;
                                }
                                double percent = moisturePercent;
                                response.onNext(Reading.newBuilder()
                                        .setId(percent < 30 ? 11 : 12)
                                        .setParcelId(request.getParcelId())
                                        .setMoisturePercent(percent)
                                        .setRecordedAt(Timestamp.newBuilder().setSeconds(1_700_000_000)
                                                .setNanos(125_000_000))
                                        .build());
                                response.onCompleted();
                            }
                        })
                        .build().start();
                http.start();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        String httpUrl() {
            return "http://127.0.0.1:" + http.getAddress().getPort();
        }

        private static void parcel(HttpExchange exchange) throws IOException {
            String id = exchange.getRequestURI().getPath().substring("/api/parcels/".length());
            switch (id) {
                case "1", "2", "3" -> respond(exchange, 200, "application/json", """
                        {"id":%s,"name":"North field","areaHectares":2.5,"cropCode":"%s","location":"Nabeul"}
                        """.formatted(id, id.equals("3") ? "UNKNOWN" : "TOMATO"));
                case "4" -> respond(exchange, 503, "text/plain", "Unavailable");
                default -> respond(exchange, 404, "text/plain", "Missing");
            }
        }

        private static void crop(HttpExchange exchange) throws IOException {
            String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            boolean unknown = request.contains(">UNKNOWN<");
            String body = unknown ? """
                    <soap:Fault>
                        <faultcode>soap:Client</faultcode>
                        <faultstring>Unknown crop code: UNKNOWN</faultstring>
                    </soap:Fault>
                    """ : """
                    <crop:GetWaterRequirementsResponse>
                        <crop:cropCode>TOMATO</crop:cropCode>
                        <crop:dailyWaterRequirementMm>5.00</crop:dailyWaterRequirementMm>
                    </crop:GetWaterRequirementsResponse>
                    """;
            if (!request.contains("GetWaterRequirementsRequest") || !(unknown || request.contains(">TOMATO<"))) {
                respond(exchange, 400, "text/plain", "Unexpected SOAP request");
                return;
            }
            respond(exchange, unknown ? 500 : 200, "text/xml; charset=UTF-8", """
                    <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"
                                   xmlns:crop="urn:agriirrig:crops:v1">
                        <soap:Body>%s</soap:Body>
                    </soap:Envelope>
                    """.formatted(body));
        }

        private static void respond(HttpExchange exchange, int status, String contentType, String body)
                throws IOException {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            try (exchange) {
                exchange.getResponseHeaders().set("Content-Type", contentType);
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        }
    }
}
