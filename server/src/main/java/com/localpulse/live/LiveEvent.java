package com.localpulse.live;

/** Tells clients that something on a line changed. They fetch the details themselves. */
public record LiveEvent(String lineId, String kind) {
}
