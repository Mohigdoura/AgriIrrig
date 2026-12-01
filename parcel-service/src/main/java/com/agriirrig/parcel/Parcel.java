package com.agriirrig.parcel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "parcels")
public class Parcel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, precision = 12, scale = 4)
    private BigDecimal areaHectares;

    @Column(nullable = false, length = 50)
    private String cropCode;

    @Column(nullable = false, length = 200)
    private String location;

    protected Parcel() {
    }

    Parcel(String name, BigDecimal areaHectares, String cropCode, String location) {
        update(name, areaHectares, cropCode, location);
    }

    void update(String name, BigDecimal areaHectares, String cropCode, String location) {
        this.name = name;
        this.areaHectares = areaHectares;
        this.cropCode = cropCode;
        this.location = location;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getAreaHectares() {
        return areaHectares;
    }

    public String getCropCode() {
        return cropCode;
    }

    public String getLocation() {
        return location;
    }
}
