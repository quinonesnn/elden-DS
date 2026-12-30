package dev.nxnative.android;

/**
 * The GPU's speed by what the game needs: free to slow down while the frame rate holds, held at full speed for a while once it drops, and not held where that does not help
 * (then the processor is what the game waits for). One reading a second. No Android classes.
 */
final class ThorPace {
    boolean full; private int low, held, hold = 15, calm, locked, good; private double sum; private int n;
    void reset() { full = false; low = held = calm = locked = good = 0; hold = 15; sum = n = 0; }
    /** fps of the last second against the cap. True when full was changed */
    boolean feed(double fps, int cap) {
        double goal = cap > 0 ? cap : 60; if (!(fps > 3) || fps > goal * 1.5) return false;   // loading, or not a reading
        if (!full) {
            if (locked > 0) locked--;
            calm++; low = fps < goal * 0.985 ? low + (fps < goal * 0.96 ? 2 : 1) : 0;
            if (low < 2 || locked > 0) return false;
            hold = calm < 40 ? Math.min(120, hold * 2) : 15;   // soon again: a place that needs it, stay longer
            full = true; held = 0; sum = n = 0; low = 0; return true;
        }
        held++; if (held > 3) { sum += fps; n++; }
        if (n == 4 && sum / n < goal * 0.965) { full = false; locked = 45; calm = 0; low = 0; hold = 15; return true; }   // no help
        if (held < hold) return false;
        full = false; calm = 0; low = 0; return true;
    }
}
