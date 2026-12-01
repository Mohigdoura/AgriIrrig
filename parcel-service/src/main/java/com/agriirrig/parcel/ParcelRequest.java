package com.agriirrig.parcel;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ParcelRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull @Positive @Digits(integer = 8, fraction = 4) BigDecimal areaHectares,
        @NotBlank @Size(max = 50) String cropCode,
        @NotBlank @Size(max = 200) String location
) {
}
