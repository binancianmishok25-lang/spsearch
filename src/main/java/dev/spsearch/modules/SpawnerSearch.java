package dev.spsearch.modules;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static dev.spsearch.SpSearchAddon.CATEGORY;

public class SpawnerSearch extends Module {
    private final SettingGroup general = settings.createGroup("General");
    private final SettingGroup rooms = settings.createGroup("Room ESP");
    private final SettingGroup spawners = settings.createGroup("Spawner ESP");
    private final SettingGroup tracers = settings.createGroup("Tracers");

    private final Setting<Integer> range = general.add(new IntSetting.Builder()
        .name("scan-range")
        .description("Horizontal scan radius in blocks. Only already-loaded chunks are scanned.")
        .defaultValue(48).range(16, 128).sliderRange(16, 128).build());

    private final Setting<Integer> verticalRange = general.add(new IntSetting.Builder()
        .name("vertical-range")
        .description("Vertical scan radius around the player.")
        .defaultValue(24).range(8, 64).sliderRange(8, 64).build());

    private final Setting<Integer> scanInterval = general.add(new IntSetting.Builder()
        .name("scan-interval")
        .description("Ticks between scans. Higher values reduce client load.")
        .defaultValue(20).range(5, 100).sliderRange(5, 60).build());

    private final Setting<Boolean> showRooms = rooms.add(new BoolSetting.Builder()
        .name("show-room-candidates").defaultValue(true).build());

    private final Setting<Integer> confidence = rooms.add(new IntSetting.Builder()
        .name("minimum-confidence")
        .description("Minimum heuristic score required for a room candidate.")
        .defaultValue(55).range(20, 95).sliderRange(20, 95).build());

    private final Setting<SettingColor> roomColor = rooms.add(new ColorSetting.Builder()
        .name("room-color").defaultValue(new SettingColor(170, 80, 255, 35)).build());

    private final Setting<Boolean> showSpawners = spawners.add(new BoolSetting.Builder()
        .name("show-spawners").defaultValue(true).build());

    private final Setting<SettingColor> spawnerColor = spawners.add(new ColorSetting.Builder()
        .name("spawner-color").defaultValue(new SettingColor(255, 65, 65, 80)).build());

    private final Setting<ShapeMode> shapeMode = general.add(new EnumSetting.Builder<ShapeMode>()
        .name("shape-mode").defaultValue(ShapeMode.Both).build());

    private final Setting<Boolean> showTracers = tracers.add(new BoolSetting.Builder()
        .name("show-tracers").defaultValue(true).build());

    private final Setting<SettingColor> tracerColor = tracers.add(new ColorSetting.Builder()
        .name("tracer-color").defaultValue(new SettingColor(190, 100, 255, 220))
        .visible(showTracers::get).build());

    private final Map<Long, RoomCandidate> roomCandidates = new HashMap<>();
    private final Map<Long, BlockPos> foundSpawners = new HashMap<>();
    private int ticks;

    public SpawnerSearch() {
        super(CATEGORY, "sp-search", "Finds visible spawners and scores dungeon-like room candidates.");
    }

    @Override
    public void onActivate() {
        roomCandidates.clear();
        foundSpawners.clear();
        ticks = 0;
    }

    @Override
    public void onDeactivate() {
        roomCandidates.clear();
        foundSpawners.clear();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) return;
        if (++ticks < scanInterval.get()) return;
        ticks = 0;
        scanLoadedArea();
    }

    private void scanLoadedArea() {
        BlockPos origin = mc.player.blockPosition();
        int horizontal = range.get();
        int vertical = verticalRange.get();
        double maxDistanceSq = (double) horizontal * horizontal;

        Map<Long, RoomCandidate> nextRooms = new HashMap<>();
        Map<Long, BlockPos> nextSpawners = new HashMap<>();

        for (int x = origin.getX() - horizontal; x <= origin.getX() + horizontal; x++) {
            for (int z = origin.getZ() - horizontal; z <= origin.getZ() + horizontal; z++) {
                double dx = x + 0.5 - mc.player.getX();
                double dz = z + 0.5 - mc.player.getZ();
                if (dx * dx + dz * dz > maxDistanceSq) continue;

                for (int y = Math.max(mc.level.getMinY(), origin.getY() - vertical);
                     y <= Math.min(mc.level.getMaxY() - 1, origin.getY() + vertical); y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!mc.level.hasChunkAt(pos)) continue;

                    BlockState state = mc.level.getBlockState(pos);
                    if (state.is(Blocks.SPAWNER)) {
                        nextSpawners.put(pos.asLong(), pos.immutable());
                        RoomCandidate candidate = scoreRoom(pos);
                        if (candidate.score >= confidence.get()) nextRooms.put(pos.asLong(), candidate);
                    } else if (state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST)) {
                        RoomCandidate candidate = scoreRoom(pos);
                        if (candidate.score >= confidence.get()) nextRooms.put(pos.asLong(), candidate);
                    }
                }
            }
        }

        roomCandidates.clear();
        roomCandidates.putAll(nextRooms);
        foundSpawners.clear();
        foundSpawners.putAll(nextSpawners);
    }

    private RoomCandidate scoreRoom(BlockPos anchor) {
        int masonry = 0;
        int floorBlocks = 0;
        int airCells = 0;
        int spawnerCount = 0;

        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                BlockPos floor = anchor.offset(x, -1, z);
                if (mc.level.hasChunkAt(floor)) {
                    BlockState floorState = mc.level.getBlockState(floor);
                    if (floorState.is(Blocks.COBBLESTONE) || floorState.is(Blocks.MOSSY_COBBLESTONE)
                        || floorState.is(Blocks.STONE_BRICKS)) floorBlocks++;
                }

                for (int y = 0; y <= 2; y++) {
                    BlockPos check = anchor.offset(x, y, z);
                    if (!mc.level.hasChunkAt(check)) continue;
                    BlockState state = mc.level.getBlockState(check);
                    if (state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE)
                        || state.is(Blocks.STONE_BRICKS) || state.is(Blocks.CRACKED_STONE_BRICKS)) masonry++;
                    if (state.isAir()) airCells++;
                    if (state.is(Blocks.SPAWNER)) spawnerCount++;
                }
            }
        }

        int score = Math.min(45, masonry * 2)
            + Math.min(25, floorBlocks)
            + (airCells >= 35 ? 15 : airCells >= 20 ? 8 : 0)
            + (spawnerCount > 0 ? 25 : 0);
        score = Math.min(100, score);

        BlockPos min = anchor.offset(-4, -1, -4);
        BlockPos max = anchor.offset(5, 4, 5);
        return new RoomCandidate(anchor.immutable(),
            new AABB(min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ()), score);
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.player == null || event.renderer == null) return;

        if (showRooms.get()) {
            Color color = new Color(roomColor.get());
            for (RoomCandidate candidate : roomCandidates.values()) {
                event.renderer.box(candidate.bounds, color, color, shapeMode.get(), 0);
                if (showTracers.get()) drawTracer(event, candidate.anchor, tracerColor.get());
            }
        }

        if (showSpawners.get()) {
            Color color = new Color(spawnerColor.get());
            for (BlockPos pos : foundSpawners.values()) {
                event.renderer.box(pos, color, color, shapeMode.get(), 0);
                if (showTracers.get()) drawTracer(event, pos, tracerColor.get());
            }
        }
    }

    private void drawTracer(Render3DEvent event, BlockPos pos, SettingColor settingColor) {
        Color color = new Color(settingColor);
        Vec3 target = Vec3.atCenterOf(pos);
        event.renderer.line(RenderUtils.center.x, RenderUtils.center.y, RenderUtils.center.z,
            target.x, target.y, target.z, color);
    }

    @Override
    public String getInfoString() {
        return foundSpawners.size() + " spawners / " + roomCandidates.size() + " rooms";
    }

    private static final class RoomCandidate {
        private final BlockPos anchor;
        private final AABB bounds;
        private final int score;

        private RoomCandidate(BlockPos anchor, AABB bounds, int score) {
            this.anchor = anchor;
            this.bounds = bounds;
            this.score = score;
        }
    }
}
