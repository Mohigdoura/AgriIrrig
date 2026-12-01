package com.agriirrig.irrigation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record Recommendation(
        Long id,
        long parcelId,
        String cropCode,
        BigDecimal parcelAreaHectares,
        long readingId,
        double moisturePercent,
        OffsetDateTime readingRecordedAt,
        int moistureThresholdPercent,
        BigDecimal dailyWaterRequirementMm,
        boolean irrigate,
        BigDecimal recommendedLiters,
        String explanation,
        OffsetDateTime createdAt
) {
}
