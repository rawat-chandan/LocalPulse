package com.localpulse.trust;

/** What the rest of the app may know about a user's trust. */
public record Trust(double weight, boolean established, boolean moderator) {

    /** The 0 to 100 score shown to users. */
    public int score() {
        return (int) Math.round(weight * 100);
    }
}
