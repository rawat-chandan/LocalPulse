package com.localpulse.network;

/** @param nameHi the Hindi name, or null where it has not been added */
public record Station(String id, String name, String nameMr, String nameHi, double lat, double lon) {
}
