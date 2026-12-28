package com.localpulse.demo;

import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Keeps the public showcase fresh: strangers can write in it, and sample reports run out after a while. */
@Configuration
@EnableScheduling
@Profile("showcase")
class ShowcaseReset implements SmartLifecycle {

    private final DemoData demo;
    private volatile boolean running;

    ShowcaseReset(DemoData demo) {
        this.demo = demo;
    }

    /** A server that sleeps misses the resets below, so every start is one. */
    @Override
    public void start() {
        reset();
        running = true;
    }

    @Override
    public void stop() {
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** Before the web server, which comes late. Otherwise the first guest could sign in and be deleted a second later. */
    @Override
    public int getPhase() {
        return 0;
    }

    /** Every two hours, daytime trains included. Removes everything visitors wrote. */
    @Scheduled(cron = "${localpulse.showcase.reset:0 0 */2 * * *}", zone = "Asia/Kolkata")
    void reset() {
        demo.clear();
        demo.load();
    }
}
