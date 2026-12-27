package com.localpulse.lost;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record NewItem(@NotNull LostService.Kind kind, @NotNull LostService.Category category, @NotBlank String lineId,
        @NotBlank String stationId, @Min(1) @Max(15) Integer coach, @NotNull LocalDate happenedOn,
        @NotBlank @Size(max = 200) String description) {
}
