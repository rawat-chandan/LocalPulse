package com.localpulse.report;

public enum ReportStatus {
    UNVERIFIED, DISPUTED, VERIFIED, REJECTED,
    /** Was true, but trusted users say it is over. */
    CLEARED;

    public boolean settled() {
        return this == VERIFIED || this == REJECTED || this == CLEARED;
    }
}
