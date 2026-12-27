package com.localpulse.community;

/** What a badge counts, and how many it takes. */
public enum Badge {
    FIRST_RIGHT(1), FIVE_IN_A_ROW(5), FAKE_SPOTTER(3), LINE_REGULAR(10), TEN_RIGHT(10), FIFTY_RIGHT(50);

    private final int needed;

    Badge(int needed) {
        this.needed = needed;
    }

    public int needed() {
        return needed;
    }
}
