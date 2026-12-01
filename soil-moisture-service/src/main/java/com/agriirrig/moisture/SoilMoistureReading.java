package com.agriirrig.moisture;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "soil_moisture_readings", indexes = {
        @Index(name = "idx_moisture_parcel_recorded", columnList = "parcel_id, recorded_at, id")
})
public class SoilMoistureReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "parcel_id", nullable = false)
    private long parcelId;

    @Column(nullable = false)
    private double moisturePercent;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    protected SoilMoistureReading() {
    }

    SoilMoistureReading(long parcelId, double moisturePercent, Instant recordedAt) {
        this.parcelId = parcelId;
        this.moisturePercent = moisturePercent;
        this.recordedAt = recordedAt;
    }

    public Long getId() {
        return id;
    }

    public long getParcelId() {
        return parcelId;
    }

    public double getMoisturePercent() {
        return moisturePercent;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }
}
