package smoke;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.GameType;
import org.mills520.plutonium.client.SparseTraversal;
import org.mills520.plutonium.client.TerrainMonitor;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.concurrent.atomic.LongAdder;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public final class WorldCheck implements FabricClientGameTest {
    public static final boolean VERIFY = Boolean.getBoolean("verifyTraversal");
    private static final AtomicInteger checked = new AtomicInteger();
    private static volatile String mismatch;

    public static void checkTraversal(SectionPos pos, RenderSectionRegion region) {
        var monitor = TerrainMonitor.current;
        if (monitor == null || !monitor.optimize) {
            return;
        }
        BlockPos min = pos.origin();
        var all = BlockPos.betweenClosed(min, min.offset(15, 15, 15));
        var candidates = SparseTraversal.positions(region, pos, all, new TerrainMonitor());
        if (candidates == all) {
            return;
        }
        var iter = candidates.iterator();
        for (var expected : all) {
            if (region.getBlockState(expected).isAir()) {
                continue;
            }
            if (!iter.hasNext() || !expected.equals(iter.next())) {
                mismatch = "Missing or reordered block " + expected;
                return;
            }
        }
        if (iter.hasNext()) {
            mismatch = "Unexpected block " + iter.next();
            return;
        }
        checked.incrementAndGet();
    }

    private static final ThreadMXBean cpu = ManagementFactory.getThreadMXBean();
    private static volatile Sample sample;

    public static final class Sample {
        private final LongAdder nanos = new LongAdder();
        private final LongAdder builds = new LongAdder();

        public void complete(long start) {
            long end = cpu.getCurrentThreadCpuTime();
            if (start >= 0 && end >= start) {
                nanos.add(end - start);
                builds.increment();
            }
        }
    }

    public static Sample measurement() {
        return sample;
    }

    public static long startCpu() {
        return cpu.getCurrentThreadCpuTime();
    }

    private static final int CAP = Integer.getInteger("fps", 30);
    private static final long[] times = new long[65536];
    private static int count;
    private static long last;

    public static void frame() {
        var limiter = net.minecraft.client.Minecraft.getInstance().getFramerateLimitTracker();
        limiter.onInputReceived();
        limiter.setFramerateLimit(CAP);
        long time = System.nanoTime();
        if (last != 0 && count < times.length) {
            times[count++] = time - last;
        }
        last = time;
    }

    public void runTest(ClientGameTestContext ctx) {
        ctx.runOnClient(client -> {
            if (Boolean.getBoolean("nearby")) {
                client.options.prioritizeChunkUpdates().set(PrioritizeChunkUpdates.NEARBY);
            }
            String backend = RenderSystem.getDevice().getDeviceInfo().backendName();
            if (!"Vulkan".equals(backend)) {
                throw new AssertionError(backend);
            }
        });
        if ("survival".equals(System.getProperty("scenes"))) {
            survival(ctx);
            return;
        }
        try (var world = ctx.worldBuilder().adjustSettings(s -> s.setSeed("872341991")).create()) {
            var connection = world.getConnection();
            connection.waitForChunksDownload();
            var server = world.getServer();
            server.runOnServer(s -> {
                var player = s.getPlayerList().getPlayers().getFirst();
                player.setGameMode(GameType.CREATIVE);
                player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
                player.teleportTo(s.overworld(), 0, 120, 0, Set.of(), 0, 15, false);
                for (int x = -3; x <= 3; x++) {
                    s.overworld().setBlockAndUpdate(new BlockPos(x, 119, 0), Blocks.STONE.defaultBlockState());
                }
            });
            ctx.waitTicks(60);
            boolean installed = FabricLoader.getInstance().isModLoaded("plutonium");
            boolean optimized = Boolean.getBoolean("optimized");
            if (optimized && !installed) throw new AssertionError("Missing Plutonium");
            int runs = Integer.getInteger("runs", 5);
            String[] scenes = System.getProperty("scenes", "quiet,lamps,edits,flight").split(",");
            for (int run = 0; run <= runs; run++) {
                for (String scene : scenes) {
                    for (int pair = 0; pair < (installed && !optimized ? 2 : 1); pair++) {
                        boolean adaptive = installed && (optimized || (run + pair) % 2 == 1);
                        server.runOnServer(s -> {
                            var player = s.getPlayerList().getPlayers().getFirst();
                            player.stopFallFlying();
                            player.teleportTo(s.overworld(), 0, 120, 0, Set.of(), 0, 15, false);
                        });
                        ctx.runOnClient(client -> {
                            for (int x = -16; x <= 16; x += 4) {
                                for (int z = -32; z <= 176; z += 4) {
                                    client.level.setBlock(new BlockPos(x, 85, z), Blocks.AIR.defaultBlockState(), 2, 0);
                                }
                            }
                            for (int x = -32; x < 32; x += 2) {
                                for (int z = 8; z < 56; z += 4) {
                                    client.level.setBlock(new BlockPos(x, 116, z), Blocks.AIR.defaultBlockState(), 2, 0);
                                }
                            }
                        });
                        ctx.waitTicks(12);
                        ctx.runOnClient(client -> {
                            if (installed) {
                                TerrainMonitor.configure(true, adaptive);
                                TerrainMonitor.current = null;
                            }
                            if (Boolean.getBoolean("timeCompiler") && cpu.isCurrentThreadCpuTimeSupported()) {
                                sample = new Sample();
                            }
                            last = 0;
                            count = 0;
                        });
                        for (int step = 0; step < 48; step++) {
                            int tick = step;
                            if (scene.equals("flight")) {
                                server.runOnServer(s -> {
                                    var player = s.getPlayerList().getPlayers().getFirst();
                                    player.startFallFlying();
                                    player.teleportTo(s.overworld(), 0, 102 - tick * 0.25,
                                            6 * Math.min(tick, 48 - tick), Set.of(), tick < 24 ? 0 : 180, 35, false);
                                });
                                ctx.runOnClient(client -> {
                                    int z = (int) client.player.getZ();
                                    if (tick == 24 && z < 100) {
                                        throw new AssertionError("Flight route did not advance to the turnaround point");
                                    }
                                    for (int x = -16; x <= 16; x += 4) {
                                        for (int dz = -32; dz <= 32; dz += 4) {
                                            int marker = Math.floorDiv(z + dz, 4) * 4;
                                            var block = tick % 2 == 0 ? Blocks.GLOWSTONE : Blocks.STONE;
                                            client.level.setBlock(new BlockPos(x, 85, marker), block.defaultBlockState(), 2, 0);
                                        }
                                    }
                                });
                            } else if (!scene.equals("quiet")) {
                                ctx.runOnClient(client -> {
                                    boolean lamps = scene.equals("lamps");
                                    var block = lamps ? Blocks.REDSTONE_LAMP.defaultBlockState()
                                            .setValue(RedstoneLampBlock.LIT, tick % 2 == 0) :
                                            (tick % 2 == 0 ? Blocks.STONE : Blocks.AIR).defaultBlockState();
                                    for (int x = -32; x < 32; x += 2) {
                                        for (int z = 8; z < 56; z += 4) {
                                            client.level.setBlock(new BlockPos(x, 116, z), block, 2, 0);
                                        }
                                    }
                                });
                            }
                            ctx.waitTick();
                        }
                        int trial = run;
                        ctx.runOnClient(client -> {
                            if (count == times.length) throw new AssertionError("Frame buffer exhausted");
                            if (count < 2) throw new AssertionError("Missing frames");
                            long elapsed = 0;
                            for (int i = 0; i < count; i++) elapsed += times[i];
                            Arrays.sort(times, 0, count);
                            if (installed && scene.equals("flight") && TerrainMonitor.current.builds.sum() == 0) {
                                throw new AssertionError("No terrain built during flight");
                            }
                            String metrics = installed ? TerrainMonitor.current.metrics() : "baseline";
                            metrics += " elapsedNs=" + elapsed + " p50us=" + times[(count - 1) / 2] / 1000 + " p95us=" + times[(count * 95 - 1) / 100] / 1000
                                    + " p999us=" + times[(count * 999 - 1) / 1000] / 1000 + " fpsLimit=" + CAP
                                    + " resolution=" + client.getWindow().getWidth() + "x" + client.getWindow().getHeight()
                                    + " priority=" + client.options.prioritizeChunkUpdates().get();
                            if (sample != null) {
                                metrics += " compilerNanos=" + sample.nanos.sum() + " measured=" + sample.builds.sum();
                                sample = null;
                            }
                            System.out.printf("PPRESULT %d %s %s %d %d %s%n", trial, scene,
                                    installed ? adaptive ? "adaptive" : "observe" : "fabric",
                                    count, times[(count * 99 - 1) / 100] / 1000, metrics);
                        });
                    }
                }
            }
            if (Arrays.asList(scenes).contains("lamps")) {
                for (String pattern : new String[]{"on", "off", "mixed", "removed"}) {
                    boolean lit = pattern.equals("on");
                    ctx.runOnClient(client -> {
                        var lamp = Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, lit);
                        for (int x = -32; x < 32; x += 2) {
                            for (int z = 8; z < 56; z += 4) {
                                var state = switch (pattern) {
                                    case "mixed" -> (x + z) % 6 == 0 ? Blocks.GLOWSTONE.defaultBlockState() : Blocks.TINTED_GLASS.defaultBlockState();
                                    case "removed" -> Blocks.AIR.defaultBlockState();
                                    default -> lamp;
                                };
                                client.level.setBlock(new BlockPos(x, 116, z), state, 2, 0);
                                if (pattern.equals("mixed") || pattern.equals("removed")) {
                                    var obstacle = pattern.equals("mixed") ? Blocks.OAK_STAIRS : Blocks.AIR;
                                    client.level.setBlock(new BlockPos(x, 117, z), obstacle.defaultBlockState(), 2, 0);
                                }
                            }
                        }
                    });
                    ctx.waitTicks(4);
                    ctx.runOnClient(client -> {
                        long hash = 1;
                        for (var pos : BlockPos.betweenClosed(-48, 100, -8, 47, 132, 72)) {
                            int light = client.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos);
                            hash = 31 * hash + light;
                        }
                        System.out.println("PPLIGHT pattern=" + pattern + " hash=" + hash);
                    });
                }
            }
            if (VERIFY) {
                if (mismatch != null || checked.get() == 0) {
                    throw new AssertionError("Traversal verification failed " + mismatch);
                }
                System.out.println("Verified traversal order for " + checked.get() + " snapshots");
            }
        }
    }

    private static long slow(int denominator) {
        int size = (count + denominator - 1) / denominator;
        long total = 0;
        for (int i = count - size; i < count; i++) total += times[i];
        return total / size;
    }

    private static void survival(ClientGameTestContext ctx) {
        boolean installed = FabricLoader.getInstance().isModLoaded("plutonium");
        boolean defaults = Boolean.getBoolean("defaults");
        if (installed != (defaults || Boolean.getBoolean("optimized"))) throw new AssertionError("Wrong client");
        String seed = System.getProperty("seed");
        ctx.runOnClient(client -> client.options.renderDistance().set(Integer.getInteger("distance", 12)));
        try (var world = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
            ctx.waitFor(c -> c.level != null && c.player != null && c.level.hasChunkAt(c.player.blockPosition()), 2400);
            var server = world.getServer();
            var origin = server.computeOnServer(s -> {
                var player = s.getPlayerList().getPlayers().getFirst();
                player.setGameMode(GameType.SURVIVAL);
                if (s.overworld().getChunkSource().getGenerator() instanceof net.minecraft.world.level.levelgen.FlatLevelSource) {
                    throw new AssertionError("Expected natural terrain");
                }
                return new BlockPos(9, s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 9, 7), 7);
            });
            ctx.waitTicks(300);
            for (int run = 0; run <= Integer.getInteger("runs"); run++) {
                for (String scene : new String[]{"vista", "turn", "trail"}) {
                    move(server, origin, 0, 0);
                    ctx.waitTicks(40);
                    ctx.runOnClient(client -> {
                        count = 0;
                        last = 0;
                    });
                    for (int step = 0; step < 120; step++) {
                        if (scene.equals("turn")) move(server, origin, 0, step * 3);
                        if (scene.equals("trail")) move(server, origin, step / 3, 0);
                        ctx.waitTick();
                    }
                    int trial = run;
                    ctx.runOnClient(client -> {
                        if (client.options.getEffectiveRenderDistance() != Integer.getInteger("distance", 12)) {
                            throw new AssertionError("Effective distance changed");
                        }
                        if (count < 100 || count == times.length || !client.player.isAlive()) throw new AssertionError("Invalid survival sample");
                        if (defaults && !org.mills520.plutonium.client.SliceCache.enabled) throw new AssertionError("Draw cache disabled");
                        if (installed && !defaults && (TerrainMonitor.current == null || !TerrainMonitor.current.optimize)) throw new AssertionError("Inactive");
                        long elapsed = Arrays.stream(times, 0, count).sum();
                        Arrays.sort(times, 0, count);
                        System.out.printf("PPRESULT %d %s %s %d %d elapsedNs=%d p95us=%d p999us=%d slow1ns=%d slow01ns=%d fpsLimit=%d resolution=%dx%d distance=%d seed=%s%n",
                                trial, scene, defaults ? "defaults" : installed ? "adaptive" : "fabric", count, times[(count * 99 - 1) / 100] / 1000,
                                elapsed, times[(count * 95 - 1) / 100] / 1000, times[(count * 999 - 1) / 1000] / 1000,
                                slow(100), slow(1000), CAP, client.getWindow().getWidth(), client.getWindow().getHeight(),
                                client.options.renderDistance().get(), seed);
                    });
                }
            }
            int cycles = Integer.getInteger("cycles");
            for (int cycle = 1; cycle <= cycles; cycle++) {
                for (int step = 0; step < 24; step++) {
                    int distance = cycle * 128 + step * 4;
                    int heading = step * 15;
                    server.runOnServer(s -> {
                        var player = s.getPlayerList().getPlayers().getFirst();
                        int x = origin.getX();
                        int z = origin.getZ() + distance;
                        var level = s.overworld();
                        level.getChunk(x >> 4, z >> 4);
                        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z);
                        player.resetFallDistance();
                        if (!player.isAlive() || y <= level.getMinY() || !player.teleportTo(level, x + 0.5, y + 1, z + 0.5,
                                Set.of(), heading, 10, false)) throw new AssertionError("Invalid exploration position");
                    });
                    ctx.waitTicks(5);
                }
                for (var dimension : java.util.List.of(net.minecraft.world.level.Level.NETHER, net.minecraft.world.level.Level.OVERWORLD)) {
                    server.runOnServer(s -> {
                        var player = s.getPlayerList().getPlayers().getFirst();
                        var target = s.getLevel(dimension);
                        target.getChunk(origin.getX() >> 4, origin.getZ() >> 4);
                        int y = dimension == net.minecraft.world.level.Level.NETHER ? 130 : target.getHeight(
                                net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, origin.getX(), origin.getZ()) + 1;
                        player.resetFallDistance();
                        if (!player.teleportTo(target, origin.getX() + 0.5, y, origin.getZ() + 0.5, Set.of(), 0, 0, false)) throw new AssertionError("Transfer failed");
                    });
                    ctx.waitFor(c -> c.level != null && c.level.dimension() == dimension && c.player != null, 1200);
                    ctx.waitTicks(40);
                    var reload = ctx.computeOnClient(c -> c.reloadResourcePacks());
                    ctx.waitFor(c -> reload.isDone(), 1200);
                    reload.join();
                    long before = installed ? ctx.computeOnClient(c -> org.mills520.plutonium.client.SliceCache.verified) : 0;
                    if (installed) ctx.waitFor(c -> org.mills520.plutonium.client.SliceCache.verified > before, 600);
                    ctx.waitTicks(40);
                    ctx.runOnClient(c -> {
                        if (!c.player.isAlive() || c.level.dimension() != dimension || (installed && !defaults && TerrainMonitor.current == null)) throw new AssertionError("Recovery failed");
                        if (installed && org.mills520.plutonium.client.SliceCache.verified <= before) throw new AssertionError("No verified slices");
                    });
                }
                System.out.println("PPCYCLE " + cycle + " verified=" + (installed ? org.mills520.plutonium.client.SliceCache.verified : 0));
            }
            if (installed && cycles > 0) {
                long verified = ctx.computeOnClient(c -> org.mills520.plutonium.client.DrawHistory.verified);
                if (verified == 0) throw new AssertionError("No verified draw groups");
                System.out.println("PPGROUPS " + verified);
                long uploads = ctx.computeOnClient(c -> org.mills520.plutonium.client.TerrainUploads.checked);
                if (uploads == 0) throw new AssertionError("No verified terrain uploads");
                System.out.println("PPUPLOADS " + uploads);
            }
            System.out.println("PPSTABLE " + cycles);
        }
    }

    private static void move(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, BlockPos origin, int distance, float yaw) {
        server.runOnServer(s -> {
            var player = s.getPlayerList().getPlayers().getFirst();
            int x = origin.getX();
            int z = origin.getZ() + distance;
            int y = s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
            player.teleportTo(s.overworld(), x + 0.5, y, z + 0.5, Set.of(), yaw, 10, false);
        });
    }
}
