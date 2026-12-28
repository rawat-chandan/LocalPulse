package com.localpulse.crowd;

import com.localpulse.integrity.Position;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** @param inCoach the coach the person is in. Without it, the one they report */
public record NewReading(@NotBlank String serviceId, @NotBlank String stationId, @Min(1) int coach,
        @Min(1) @Max(4) int level, @NotNull @Valid Position position, @Min(1) Integer inCoach) {

    public NewReading {
        inCoach = inCoach == null ? Integer.valueOf(coach) : inCoach;
    }

    public NewReading(String serviceId, String stationId, int coach, int level, Position position) {
        this(serviceId, stationId, coach, level, position, null);
    }
}
