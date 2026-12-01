package com.agriirrig.moisture;

import com.agriirrig.moisture.v1.GetLatestReadingRequest;
import com.agriirrig.moisture.v1.Reading;
import com.agriirrig.moisture.v1.RecordReadingRequest;
import com.agriirrig.moisture.v1.SimulateReadingsRequest;
import com.agriirrig.moisture.v1.SoilMoistureServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(properties = {
        "grpc.server.port=-1",
        "grpc.server.in-process-name=soil-moisture-test",
        "spring.datasource.url=jdbc:h2:mem:soil-moisture-test",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class SoilMoistureGrpcTest {

    private final SoilMoistureRepository repository;
    private ManagedChannel channel;
    private SoilMoistureServiceGrpc.SoilMoistureServiceBlockingStub stub;

    @Autowired
    SoilMoistureGrpcTest(SoilMoistureRepository repository) {
        this.repository = repository;
    }

    @BeforeEach
    void connect() {
        channel = InProcessChannelBuilder.forName("soil-moisture-test").build();
        stub = SoilMoistureServiceGrpc.newBlockingStub(channel);
    }

    @AfterEach
    void disconnect() {
        channel.shutdownNow();
    }

    @Test
    void recordsMeasurementsAndReturnsTheLatestForEachParcel() {
        var first = record(10, 0);
        var latest = record(10, 37.5);
        var neighbor = record(11, 100);

        assertThat(first.getMoisturePercent()).isZero();
        assertThat(latest.getId()).isGreaterThan(first.getId());
        assertThat(latest.getParcelId()).isEqualTo(10);
        assertThat(latest.getMoisturePercent()).isEqualTo(37.5);
        assertThat(latest.hasRecordedAt()).isTrue();
        assertThat(latest(10)).isEqualTo(latest);
        assertThat(latest(11)).isEqualTo(neighbor);
    }

    @Test
    void rejectsInvalidInputAndReportsMissingReadings() {
        assertStatus(Status.Code.INVALID_ARGUMENT, () -> record(0, 30));
        assertStatus(Status.Code.INVALID_ARGUMENT, () -> latest(-1));
        assertStatus(Status.Code.INVALID_ARGUMENT, () -> client().recordReading(
                RecordReadingRequest.newBuilder().setParcelId(20).build()));
        for (double percent : new double[]{-1, 101, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertStatus(Status.Code.INVALID_ARGUMENT, () -> record(20, percent));
        }
        assertStatus(Status.Code.INVALID_ARGUMENT, () -> client().simulateReadings(simulation(0, 1)).hasNext());
        assertStatus(Status.Code.INVALID_ARGUMENT, () -> client().simulateReadings(simulation(20, 0)).hasNext());
        assertStatus(Status.Code.INVALID_ARGUMENT, () -> client().simulateReadings(simulation(20, 21)).hasNext());
        assertStatus(Status.Code.NOT_FOUND, () -> latest(20));
    }

    @Test
    void streamsAndPersistsTheRequestedReadings() {
        var readings = new ArrayList<Reading>();
        client().simulateReadings(simulation(30, 2)).forEachRemaining(readings::add);

        assertThat(readings).hasSize(2).allSatisfy(reading -> {
            assertThat(reading.getParcelId()).isEqualTo(30);
            assertThat(reading.getMoisturePercent()).isBetween(20.0, 40.0);
            assertThat(reading.hasRecordedAt()).isTrue();
        });
        var ids = readings.stream().map(Reading::getId).toList();
        assertThat(repository.findAllById(ids)).extracting(SoilMoistureReading::getId)
                .containsExactlyInAnyOrderElementsOf(ids);
        assertThat(latest(30)).isEqualTo(readings.get(1));
    }

    private SoilMoistureServiceGrpc.SoilMoistureServiceBlockingStub client() {
        return stub.withDeadlineAfter(10, TimeUnit.SECONDS);
    }

    private Reading record(long parcelId, double percent) {
        return client().recordReading(RecordReadingRequest.newBuilder()
                .setParcelId(parcelId).setMoisturePercent(percent).build());
    }

    private Reading latest(long parcelId) {
        return client().getLatestReading(GetLatestReadingRequest.newBuilder().setParcelId(parcelId).build());
    }

    private static SimulateReadingsRequest simulation(long parcelId, int count) {
        return SimulateReadingsRequest.newBuilder().setParcelId(parcelId).setCount(count).build();
    }

    private static void assertStatus(Status.Code status, Executable call) {
        assertThat(assertThrows(StatusRuntimeException.class, call).getStatus().getCode()).isEqualTo(status);
    }
}
