package com.localpulse.integrity;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.PositiveOrZero;

/** Where the phone says it is. Used for the check and then dropped. */
public record Position(@DecimalMin("-90") @DecimalMax("90") double lat,
        @DecimalMin("-180") @DecimalMax("180") double lon,
        @PositiveOrZero double accuracyM) {
}
