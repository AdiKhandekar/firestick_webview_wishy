package org.wishy.browser;

final class ScrubClock {
    static int speed(long ms) {
        return ms < 500 ? 0 : ms < 2000 ? 5 : ms < 4000 ? 20 : ms < 7000 ? 60 : 120;
    }

    static double seconds(long ms) {
        if (ms < 500) return 0;
        if (ms < 2000) return (ms - 500) * .005;
        if (ms < 4000) return 7.5 + (ms - 2000) * .020;
        if (ms < 7000) return 47.5 + (ms - 4000) * .060;
        return 227.5 + (ms - 7000) * .120;
    }
}
