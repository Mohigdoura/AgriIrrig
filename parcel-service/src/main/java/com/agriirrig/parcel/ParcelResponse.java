package com.agriirrig.parcel;

import java.math.BigDecimal;

public record ParcelResponse(Long id, String name, BigDecimal areaHectares, String cropCode, String location) {

    static ParcelResponse from(Parcel parcel) {
        return new ParcelResponse(parcel.getId(), parcel.getName(), parcel.getAreaHectares(),
                parcel.getCropCode(), parcel.getLocation());
    }
}
