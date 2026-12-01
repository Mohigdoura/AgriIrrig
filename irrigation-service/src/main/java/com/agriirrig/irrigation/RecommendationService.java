package com.agriirrig.irrigation;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Service
class RecommendationService {

    private static final int MOISTURE_THRESHOLD_PERCENT = 30;
    private static final BigDecimal LITERS_PER_MM_PER_HECTARE = BigDecimal.valueOf(10_000);

    private final RecommendationSources sources;
    private final RecommendationRepository repository;

    RecommendationService(RecommendationSources sources, RecommendationRepository repository) {
        this.sources = sources;
        this.repository = repository;
    }

    Recommendation create(long parcelId) {
        var parcel = sources.getParcel(parcelId);
        var reading = sources.getLatestReading(parcelId);
        var crop = sources.getWaterRequirements(parcel.cropCode());

        double moisturePercent = reading.getMoisturePercent();
        BigDecimal dailyWaterRequirement = crop.getDailyWaterRequirementMm();
        boolean irrigate = moisturePercent < MOISTURE_THRESHOLD_PERCENT;
        BigDecimal liters = irrigate
                ? dailyWaterRequirement.multiply(parcel.areaHectares()).multiply(LITERS_PER_MM_PER_HECTARE)
                : BigDecimal.ZERO;
        String explanation = irrigate
                ? "Soil moisture of %s%% is below the %d%% threshold. Apply one day's crop water requirement."
                        .formatted(moisturePercent, MOISTURE_THRESHOLD_PERCENT)
                : "Soil moisture of %s%% meets the %d%% threshold. No irrigation is recommended."
                        .formatted(moisturePercent, MOISTURE_THRESHOLD_PERCENT);

        var recordedAt = reading.getRecordedAt();
        var readingTime = Instant.ofEpochSecond(recordedAt.getSeconds(), recordedAt.getNanos()).atOffset(ZoneOffset.UTC);
        return repository.save(new Recommendation(null, parcelId, parcel.cropCode(), parcel.areaHectares(),
                reading.getId(), moisturePercent, readingTime, MOISTURE_THRESHOLD_PERCENT, dailyWaterRequirement,
                irrigate, liters, explanation, OffsetDateTime.now(ZoneOffset.UTC)));
    }
}
