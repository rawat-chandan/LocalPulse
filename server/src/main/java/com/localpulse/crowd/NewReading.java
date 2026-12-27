package com.localpulse.crowd;

import com.localpulse.integrity.Position;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record NewReading(@NotBlank String serviceId, @NotBlank String stationId, @Min(1) int coach,
        @Min(1) @Max(4) int level, @NotNull @Valid Position position) {
}
