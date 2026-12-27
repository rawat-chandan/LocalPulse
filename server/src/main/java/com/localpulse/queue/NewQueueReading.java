package com.localpulse.queue;

import com.localpulse.integrity.Position;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record NewQueueReading(@Min(1) @Max(4) int level, @NotNull @Valid Position position) {
}
