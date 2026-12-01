package com.agriirrig.moisture;

import com.agriirrig.moisture.v1.GetLatestReadingRequest;
import com.agriirrig.moisture.v1.Reading;
import com.agriirrig.moisture.v1.RecordReadingRequest;
import com.agriirrig.moisture.v1.SimulateReadingsRequest;
import com.agriirrig.moisture.v1.SoilMoistureServiceGrpc;
import com.google.protobuf.Timestamp;
import io.grpc.Status;
import io.grpc.stub.ServerCallStreamObserver;
import io.grpc.stub.StreamObserver;
import net.devh.boot.grpc.server.service.GrpcService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.TaskScheduler;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.ThreadLocalRandom;

@GrpcService
public class SoilMoistureGrpcService extends SoilMoistureServiceGrpc.SoilMoistureServiceImplBase {

    private static final Logger LOGGER = LoggerFactory.getLogger(SoilMoistureGrpcService.class);
    private static final int MAX_SIMULATED_READINGS = 20;

    private final SoilMoistureRepository repository;
    private final TaskScheduler scheduler;

    SoilMoistureGrpcService(SoilMoistureRepository repository, TaskScheduler scheduler) {
        this.repository = repository;
        this.scheduler = scheduler;
    }

    @Override
    public void recordReading(RecordReadingRequest request, StreamObserver<Reading> response) {
        if (rejectInvalidParcelId(request.getParcelId(), response)) {
            return;
        }
        double percent = request.getMoisturePercent();
        if (!request.hasMoisturePercent() || !Double.isFinite(percent) || percent < 0 || percent > 100) {
            response.onError(Status.INVALID_ARGUMENT
                    .withDescription("moisturePercent must be between 0 and 100").asRuntimeException());
            return;
        }
        try {
            sendReading(response, saveReading(request.getParcelId(), percent));
        } catch (DataAccessException e) {
            reportStorageError(response, e);
        }
    }

    @Override
    public void getLatestReading(GetLatestReadingRequest request, StreamObserver<Reading> response) {
        if (rejectInvalidParcelId(request.getParcelId(), response)) {
            return;
        }
        try {
            repository.findFirstByParcelIdOrderByRecordedAtDescIdDesc(request.getParcelId()).ifPresentOrElse(
                    reading -> sendReading(response, toProto(reading)),
                    () -> response.onError(Status.NOT_FOUND.withDescription("No readings for this parcel")
                            .asRuntimeException()));
        } catch (DataAccessException e) {
            reportStorageError(response, e);
        }
    }

    @Override
    public void simulateReadings(SimulateReadingsRequest request, StreamObserver<Reading> response) {
        if (rejectInvalidParcelId(request.getParcelId(), response)) {
            return;
        }
        int count = request.getCount();
        if (count < 1 || count > MAX_SIMULATED_READINGS) {
            response.onError(Status.INVALID_ARGUMENT
                    .withDescription("count must be between 1 and " + MAX_SIMULATED_READINGS).asRuntimeException());
            return;
        }
        scheduleReading(request.getParcelId(), count, (ServerCallStreamObserver<Reading>) response);
    }

    private void scheduleReading(long parcelId, int remaining, ServerCallStreamObserver<Reading> stream) {
        try {
            scheduler.schedule(() -> emitReading(parcelId, remaining, stream), Instant.now().plusSeconds(1));
        } catch (TaskRejectedException e) {
            stream.onError(Status.UNAVAILABLE.withDescription("Reading simulation is shutting down")
                    .asRuntimeException());
        }
    }

    private void emitReading(long parcelId, int remaining, ServerCallStreamObserver<Reading> stream) {
        if (stream.isCancelled()) {
            return;
        }
        if (!stream.isReady()) {
            scheduleReading(parcelId, remaining, stream);
            return;
        }
        Reading reading;
        try {
            reading = saveReading(parcelId, ThreadLocalRandom.current().nextInt(20, 41));
        } catch (DataAccessException e) {
            reportStorageError(stream, e);
            return;
        }
        if (stream.isCancelled()) {
            return;
        }
        stream.onNext(reading);
        if (remaining == 1) {
            stream.onCompleted();
        } else {
            scheduleReading(parcelId, remaining - 1, stream);
        }
    }

    private Reading saveReading(long parcelId, double percent) {
        Instant recordedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        return toProto(repository.save(new SoilMoistureReading(parcelId, percent, recordedAt)));
    }

    private static Reading toProto(SoilMoistureReading reading) {
        Instant recordedAt = reading.getRecordedAt();
        return Reading.newBuilder()
                .setId(reading.getId())
                .setParcelId(reading.getParcelId())
                .setMoisturePercent(reading.getMoisturePercent())
                .setRecordedAt(Timestamp.newBuilder()
                        .setSeconds(recordedAt.getEpochSecond())
                        .setNanos(recordedAt.getNano()))
                .build();
    }

    private static void sendReading(StreamObserver<Reading> response, Reading reading) {
        response.onNext(reading);
        response.onCompleted();
    }

    private static boolean rejectInvalidParcelId(long parcelId, StreamObserver<Reading> response) {
        if (parcelId > 0) {
            return false;
        }
        response.onError(Status.INVALID_ARGUMENT.withDescription("parcelId must be positive").asRuntimeException());
        return true;
    }

    private static void reportStorageError(StreamObserver<Reading> response, DataAccessException e) {
        LOGGER.error("Soil moisture storage operation failed", e);
        response.onError(Status.INTERNAL.withDescription("Soil moisture storage operation failed").asRuntimeException());
    }
}
