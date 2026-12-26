package org.mills520.plutonium.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.SectionUpdateTracker.SectionDirtyState;
import net.minecraft.world.phys.Vec3;
import org.mills520.plutonium.Plutonium;
import org.mills520.plutonium.terrain.TerrainPolicy;
import org.mills520.plutonium.terrain.TerrainPolicy.Priority;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.concurrent.atomic.LongAdder;

public final class TerrainMonitor {
    public static volatile TerrainMonitor current;
    public final long id = System.nanoTime();
    private static boolean enabled;
    private static boolean experimental;
    public final boolean optimize = experimental;
    public final LongAdder sparse = new LongAdder();
    public final LongAdder empty = new LongAdder();
    public final LongAdder compileCpu = new LongAdder();
    private final TerrainPolicy policy = new TerrainPolicy();
    private final IdentityHashMap<SectionDirtyState, Entry> entries = new IdentityHashMap<>();
    public final LongAdder builds = new LongAdder();
    public final LongAdder cancelled = new LongAdder();
    public final LongAdder cancelledCpu = new LongAdder();
    public final LongAdder uploaded = new LongAdder();
    public final LongAdder unused = new LongAdder();
    public final LongAdder drawn = new LongAdder();
    private final long[] times = new long[600];
    private long frame;
    private long previous;
    private long discarded;
    private long requests;
    private long held;
    private long maxAge;
    private int repeats;
    private int interventions;
    private boolean active;
    private Vec3 camera;

    private static final class Entry {
        final long node;
        final RenderSection section;
        final TerrainPolicy.History history = new TerrainPolicy.History();
        long seen = -100;

        Entry(RenderSection section) {
            this.section = section;
            this.node = section.getSectionNode();
        }
    }

    public static void configure(boolean requested, boolean takeover) {
        enabled = requested;
        experimental = takeover;
    }

    public static void begin(Vec3 camera) {
        if (!enabled) {
            return;
        }
        var device = RenderSystem.tryGetDevice();
        if (device == null || !"Vulkan".equalsIgnoreCase(device.getDeviceInfo().backendName())) {
            current = null;
            return;
        }
        if (current == null) {
            current = new TerrainMonitor();
            Plutonium.LOGGER.info("Vulkan terrain monitoring active, adaptive scheduling={}", experimental);
        }
        current.nextFrame(camera, System.nanoTime());
    }

    private void nextFrame(Vec3 position, long now) {
        camera = position;
        long elapsed = previous == 0 ? 0 : now - previous;
        previous = now;
        long total = unused.sum() + cancelled.sum();
        int limit = Minecraft.getInstance().getFramerateLimitTracker().getFramerateLimit();
        active = policy.frame(elapsed, limit, (int) (total - discarded), repeats) && experimental;
        repeats = 0;
        discarded = total;
        if (active) {
            interventions++;
        }
        times[(int) (frame++ % times.length)] = elapsed;
        if (frame % times.length == 0) {
            entries.values().removeIf(entry -> frame - entry.seen > 600);
            long[] sorted = times.clone();
            Arrays.sort(sorted);
            Plutonium.LOGGER.info("Terrain frames={} p99us={} requests={} builds={} cancelled={} cancelledCpuUs={} uploaded={} drawCandidates={} replacedUnused={} activeFrames={} deferrals={} maxHoldFrames={} sparse={} empty={} compileUs={}",
                    frame, sorted[593] / 1000, requests, builds.sum(), cancelled.sum(), cancelledCpu.sum() / 1000,
                    uploaded.sum(), drawn.sum(), unused.sum(), interventions, held, maxAge,
                    sparse.sum(), empty.sum(), compileCpu.sum() / 1000);
        }
    }

    public String metrics() {
        return "builds=" + builds.sum() + " cancelled=" + cancelled.sum() + " cpuUs=" + cancelledCpu.sum() / 1000
                + " uploaded=" + uploaded.sum() + " draws=" + drawn.sum() + " unused=" + unused.sum()
                + " active=" + interventions + " held=" + held + " maxAge=" + maxAge
                + " sparse=" + sparse.sum() + " empty=" + empty.sum() + " compileUs=" + compileCpu.sum() / 1000;
    }

    public boolean hold(SectionDirtyState state, RenderSection section) {
        requests++;
        if (section.getSectionNode() != state.getSectionNode()
                || !(section.getSectionMesh() instanceof MeshTracking mesh)) {
            entries.remove(state);
            return false;
        }
        Entry entry = entries.get(state);
        if (entry == null || entry.node != state.getSectionNode() || entry.section != section) {
            if (entries.size() >= 16384) {
                return false;
            }
            entry = new Entry(section);
            entries.put(state, entry);
        }
        long age = entry.history.age(frame);
        if (age == 0 && frame - entry.seen <= 8) {
            repeats++;
        }
        entry.seen = frame;
        Priority priority = state.isDirtyFromPlayer() ? Priority.PLAYER :
                section.getBoundingBox().distanceToSqr(camera) <= 32 * 32 ? Priority.NEAR : Priority.DISTANT;
        if (entry.history.hold(frame, System.nanoTime(), priority, active && mesh.plutonium$ready())) {
            held++;
            return true;
        }
        maxAge = Math.max(maxAge, age);
        return false;
    }
}
