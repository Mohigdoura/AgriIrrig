package com.agriirrig.crop;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Optional;

@Repository
class CropRepository {

    private final JdbcClient jdbc;

    CropRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Crop> findByCode(String code) {
        return jdbc.sql("""
                SELECT crop_code, name, daily_water_requirement_mm
                FROM crops
                WHERE crop_code = :code
                """)
                .param("code", code)
                .query((row, rowNumber) -> new Crop(
                        row.getString("crop_code"),
                        row.getString("name"),
                        row.getBigDecimal("daily_water_requirement_mm")))
                .optional();
    }

    record Crop(String code, String name, BigDecimal dailyWaterRequirementMm) {
    }
}
