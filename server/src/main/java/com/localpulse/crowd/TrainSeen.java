package com.localpulse.crowd;

/** Someone near the station reported being on this train, so it did run. */
public record TrainSeen(String serviceId, String stationId) {
}
