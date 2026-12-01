package com.agriirrig.moisture;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SoilMoistureRepository extends JpaRepository<SoilMoistureReading, Long> {

    Optional<SoilMoistureReading> findFirstByParcelIdOrderByRecordedAtDescIdDesc(long parcelId);
}
