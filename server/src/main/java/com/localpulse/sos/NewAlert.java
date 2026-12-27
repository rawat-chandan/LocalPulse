package com.localpulse.sos;

import com.localpulse.integrity.Position;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record NewAlert(String serviceId, @Min(1) @Max(15) Integer coach, @NotNull @Valid Position position) {
}
