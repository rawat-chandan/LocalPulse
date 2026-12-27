package com.localpulse.report;

import java.time.Instant;

import com.localpulse.common.ReportType;
import com.localpulse.integrity.Position;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** @param madeAt when it was written, if the phone had no network then. Null means now */
public record NewReport(
        @NotNull ReportType type,
        @NotBlank String lineId,
        @NotBlank String stationId,
        String serviceId,
        @Min(1) @Max(20) Integer platform,
        @Min(1) @Max(240) Integer delayMinutes,
        @Size(max = 280) String note,
        @Valid Position position,
        @Min(1) @Max(3) Integer waterLevel,
        Instant madeAt) {

    public NewReport(ReportType type, String lineId, String stationId, String serviceId, Integer platform,
            Integer delayMinutes, String note, Position position) {
        this(type, lineId, stationId, serviceId, platform, delayMinutes, note, position, null, null);
    }

    public NewReport(ReportType type, String lineId, String stationId, String serviceId, Integer platform,
            Integer delayMinutes, String note, Position position, Integer waterLevel) {
        this(type, lineId, stationId, serviceId, platform, delayMinutes, note, position, waterLevel, null);
    }
}
