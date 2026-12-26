package org.mills520.plutonium.terrain;

public final class TerrainPolicy {
    public enum Priority {
        PLAYER(1), NEAR(2), DISTANT(4);

        private final int frames;

        Priority(int frames) {
            this.frames = frames;
        }
    }

    public static final class History {
        private long lastRelease = -100;
        private long firstFrame = -1;
        private long firstTime;
        private int limit;

        public boolean hold(long frame, long now, Priority priority, boolean active) {
            if (active && (firstFrame >= 0 || frame - lastRelease <= 8)) {
                if (firstFrame < 0) {
                    firstFrame = frame;
                    firstTime = now;
                    limit = priority.frames;
                }
                limit = Math.min(limit, priority.frames);
                if (frame - firstFrame < limit && now - firstTime < 50_000_000L) {
                    return true;
                }
            }
            firstFrame = -1;
            lastRelease = frame;
            return false;
        }

        public long age(long frame) {
            return firstFrame < 0 ? 0 : frame - firstFrame;
        }
    }

    private double baseline;
    private int samples;
    private int slow;
    private int waste;
    private int repeats;
    private int pressure;
    private int recovered;
    private int cooldown;
    private int activeWindows;
    private double initialSlow;
    private boolean active;

    public boolean frame(long elapsed, int fpsLimit, int discarded, int repeated) {
        if (elapsed <= 0 || elapsed > 500_000_000L) {
            active = false;
            samples = slow = waste = repeats = pressure = recovered = activeWindows = 0;
            baseline = 0;
            return false;
        }
        if (baseline == 0) {
            baseline = elapsed;
        }
        double budget = Math.max(baseline, fpsLimit > 0 ? 1e9 / fpsLimit : 0);
        if (elapsed > budget * 1.2) {
            slow++;
        }
        if (!active) {
            baseline += (elapsed - baseline) * (elapsed < baseline ? 0.1 : 0.005);
        }
        waste += discarded;
        repeats += repeated;
        if (++samples < 30) {
            return active;
        }
        if (active) {
            recovered = slow <= 2 || repeats < 2 ? recovered + 1 : 0;
            if (recovered >= 2 || ++activeWindows >= 4 && slow >= initialSlow) {
                active = false;
                cooldown = recovered >= 2 ? 1 : 4;
                pressure = 0;
            }
        } else if (cooldown > 0) {
            cooldown--;
        } else {
            pressure = slow >= 6 && waste >= 2 && repeats >= 2 ? pressure + 1 : 0;
            if (pressure >= 2) {
                active = true;
                initialSlow = slow;
                recovered = activeWindows = 0;
            }
        }
        samples = slow = waste = repeats = 0;
        return active;
    }
}
