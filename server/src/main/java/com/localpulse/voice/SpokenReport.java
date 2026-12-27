package com.localpulse.voice;

import com.localpulse.common.ReportType;

/**
 * What a sentence seems to say. Anything not understood is null, and the person fills it in.
 *
 * @param denied the sentence says that the problem is not there, as in "the train is not late"
 */
public record SpokenReport(ReportType type, Integer delayMinutes, Integer platform, Integer waterLevel, String stationId,
        boolean denied) {
}
