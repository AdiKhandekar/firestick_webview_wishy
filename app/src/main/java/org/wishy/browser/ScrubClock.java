package org.wishy.browser;
final class ScrubClock {
    static int speed(long ms) { return ms < 2000 ? 2 : ms < 5000 ? 5 : ms < 10000 ? 10 : 20; }
    static double seconds(long ms) {
        double t = ms / 1000.0;
        return 2*Math.max(0,t-.5) + 3*Math.max(0,t-2) + 5*Math.max(0,t-5) + 10*Math.max(0,t-10);
    }
}
