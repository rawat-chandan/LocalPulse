package com.localpulse.report;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** What an author can change. The kind of problem and the station stay: another one is another report. */
public record ReportEdit(
        String serviceId,
        @Min(1) @Max(20) Integer platform,
        @Min(1) @Max(240) Integer delayMinutes,
        @Size(max = 280) String note,
        @Min(1) @Max(3) Integer waterLevel) {
}
