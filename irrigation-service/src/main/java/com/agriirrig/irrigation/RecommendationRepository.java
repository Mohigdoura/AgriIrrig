package com.agriirrig.irrigation;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Repository
class RecommendationRepository {

    private final JdbcClient jdbc;

    RecommendationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public Recommendation save(Recommendation recommendation) {
        var key = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO recommendations (
                    parcel_id, crop_code, parcel_area_hectares, reading_id, moisture_percent, reading_recorded_at,
                    moisture_threshold_percent, daily_water_requirement_mm, irrigate, recommended_liters,
                    explanation, created_at
                ) VALUES (
                    :parcelId, :cropCode, :parcelAreaHectares, :readingId, :moisturePercent, :readingRecordedAt,
                    :moistureThresholdPercent, :dailyWaterRequirementMm, :irrigate, :recommendedLiters,
                    :explanation, :createdAt
                )
                """)
                .paramSource(recommendation)
                .update(key, "ID");
        return findById(Objects.requireNonNull(key.getKey()).longValue()).orElseThrow();
    }

    Optional<Recommendation> findById(long id) {
        return jdbc.sql("SELECT * FROM recommendations WHERE id = :id")
                .param("id", id)
                .query(Recommendation.class)
                .optional();
    }

    List<Recommendation> findByParcelId(long parcelId) {
        return jdbc.sql("""
                SELECT * FROM recommendations
                WHERE parcel_id = :parcelId
                ORDER BY created_at DESC, id DESC
                """)
                .param("parcelId", parcelId)
                .query(Recommendation.class)
                .list();
    }
}
