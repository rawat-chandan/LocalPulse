package com.localpulse.demo;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Keeps the public showcase fresh: strangers can write in it, and sample reports run out after a while. */
@Configuration
@EnableScheduling
@Profile("showcase")
class ShowcaseReset {

    private final DemoData demo;

    ShowcaseReset(DemoData demo) {
        this.demo = demo;
    }

    /** Every two hours, daytime trains included. Removes everything visitors wrote. */
    @Scheduled(cron = "${localpulse.showcase.reset:0 0 */2 * * *}", zone = "Asia/Kolkata")
    void reset() {
        demo.clear();
        demo.load();
    }
}
