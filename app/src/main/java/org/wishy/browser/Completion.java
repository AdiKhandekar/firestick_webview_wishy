package org.wishy.browser;

/** Whole-second checkpoints. A short rewind across the cutoff should not revive credits. */
final class Completion {
    private String completed;
    static boolean reached(int position, int duration) {
        return duration - position <= Math.min(duration / 20, 120);
    }
    boolean accept(String key, int position, int duration) {
        if (reached(position, duration)) {
            if (key.equals(completed)) return false;
            completed = key;
            return true;
        }
        if (key.equals(completed)) {
            if (reached(position + 30, duration)) return false;
            completed = null;
        }
        return true;
    }
    void reset() { completed = null; }
}
