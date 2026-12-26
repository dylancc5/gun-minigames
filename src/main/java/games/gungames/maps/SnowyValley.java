package games.gungames.maps;

import games.gungames.core.Arena;
import games.gungames.core.Spot;
import games.gungames.maps.Terrain.Pad;
import games.gungames.maps.Terrain.Ridge;
import games.gungames.maps.Terrain.Trench;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import static games.gungames.maps.Arenas.hill;
import static games.gungames.maps.Arenas.spot;

/** Two long ridges look at each other across a valley. Trenches and a mine tunnel lead up each ridge out of sight, and the far slopes are hidden from the other side. */
final class SnowyValley implements GameMap {
    private static final int X = 2500, RX = 34, RZ = 50, H = 32, REACH = 66;
    static final Paint SNOW = Paint.of(Blocks.SNOW_BLOCK);
    static final Paint CLIFF = Paint.of(Blocks.STONE).speck(Blocks.ANDESITE, 0.3).speck(Blocks.TUFF, 0.15);
    static final Paint LOGS = (x, y, z) -> States.axis(Noise.at(x, y, z, 51) < 0.25 ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.SPRUCE_LOG, Axis.X);
    static final BlockState STEP = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 5), DUSTING = Blocks.SNOW.defaultBlockState();

    private static final Pad LODGE = new Pad(0, 0, 3, 9), PLANE = new Pad(-22, 5, 3, 7), CAMP = new Pad(22, -5, 3, 7), NORTH_CREST = new Pad(-13, -34, 11, 5), SOUTH_CREST = new Pad(13, 34, 11, 5);
    private static final List<Pad> PADS = List.of(LODGE, PLANE, CAMP, NORTH_CREST, SOUTH_CREST);
    private static final List<Ridge> RIDGES = Terrain.twins(new Ridge(-16, -52, -17, -42, 1.8, 13), new Ridge(1, -52, 0, -41, 1.8, 13), new Ridge(16, -52, 15, -42, 1.8, 13),
                    new Ridge(-36, 19, -30, 17, 2, 9), new Ridge(-36, -9, -29, -7, 2, 8), new Ridge(36, -6, 31, -6, 1.6, 7), new Ridge(-10, 14, -9, 15, 1.8, 7), new Ridge(5, 21, 7, 21, 1.8, 9),
                    new Ridge(-3, -34, -2, -33, 1.6, 14), new Ridge(-26, -34, -25, -34, 1.6, 14), new Ridge(7, -36, 8, -36, 1.4, 13));
    private static final List<Trench> TRENCHES = List.of(new Trench(2, -3, -13, -9, -19, -5, -25, -11, -31), new Trench(2, 3, 13, 9, 19, 5, 25, 11, 31));

    private static final Terrain LAND = new Terrain(REACH, SnowyValley::ground, 9, PADS, SnowyValley::rock, TRENCHES);

    private final Arena arena = Arenas.box("snowy_valley", "Snowy Valley", "Ridge to ridge", Items.SNOWBALL, X, RX, RZ, H,
            on(-25, -46, 0), on(-8, -46, 0), on(8, -46, 0), on(25, -46, 0), on(25, 46, 180), on(8, 46, 180), on(-8, 46, 180), on(-25, 46, 180),
            on(-32, -2, -90), on(32, 2, 90), on(-31, 15, 180), on(31, -13, 0))
            .withHills(PADS.stream().map(p -> hill(p.x(), (int) p.h(), p.z())).toArray(net.minecraft.core.BlockPos[]::new));

    private static Spot on(int x, int z, float yaw) { return spot(x, LAND.feet(x, z), z, yaw); }

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 1; }

    private static double stream(double x) { return 7 * Math.sin(x * Math.PI / 34); }

    private static double ground(int x, int z) {
        double out = Math.abs(z), crest = 10.5 + Noise.smooth(x, z, 14, 52) * 2.5;
        double floor = 3 + Noise.smooth(x, z, 13, 53) * 1.6;
        double h = out < 33 ? Mth.lerp(Mth.smoothstep(Mth.clamp((out - 14) / 19, 0, 1)), floor, crest) : Mth.lerp(Mth.smoothstep(Mth.clamp((out - 37) / 7, 0, 1)), crest, 8);
        double bank = Mth.clamp((Math.abs(z - stream(x)) / Math.sqrt(1 + Math.pow(0.65 * Math.cos(x * Math.PI / 34), 2)) - 1.5) / 4, 0, 1);
        return Mth.lerp(Mth.smoothstep(bank), 1, h);
    }

    private static double rock(int x, int z) {
        double edge = Math.max(Math.abs(x) - RX, Math.abs(z) - RZ) + Noise.smooth(x, z, 8, 54) * 4.5 - 1;
        if (edge > 0 || Math.abs(x) >= RX || Math.abs(z) >= RZ) {
            if (Math.max(Math.abs(x) - RX, Math.abs(z) - RZ) > 15) return 0;
            return 17 + Noise.smooth(x, z, 9, 55) * 7 + Math.max(0, edge) * 0.9;
        }
        return Terrain.highest(RIDGES, x, z);
    }

    @Override public void build(Brush world) {
        Brush b = world.at(X, Arenas.Y, 0);
        LAND.build(b, SnowyValley::surface, Paint.of(Blocks.STONE), STEP, CLIFF, SNOW);
        tunnel(b, 18, -20, -45);
        tunnel(b, -18, 20, 45);
        lodge(b.at(LODGE.x(), 3, LODGE.z()));
        plane(b.at(PLANE.x(), 3, PLANE.z()));
        camp(b.at(CAMP.x(), 3, CAMP.z()));
        crest(b.at(NORTH_CREST.x(), 11, NORTH_CREST.z()));
        crest(b.at(SOUTH_CREST.x(), 11, SOUTH_CREST.z()).turn(Rotation.CLOCKWISE_180));
        cover(b);
        b.ambient(-RX + 1, 0, -RZ + 1, RX - 1, H - 4, RZ - 1, 14, 3);
        b.enclose(-RX, 0, -RZ, RX, H, RZ);
    }

    private static BlockState surface(int x, int y, int z) {
        return (Math.abs(z - stream(x)) < 1.6 && LAND.feet(x, z) == y + 1 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK).defaultBlockState();
    }

    /** A mine through the ridge with timber frames. */
    private void tunnel(Brush b, int x, int z1, int z2) {
        LAND.tunnel(b, x, z1, z2, Paint.of(Blocks.COARSE_DIRT).speck(Blocks.GRAVEL, 0.3), Blocks.SPRUCE_SLAB.defaultBlockState());
        for (int i = 4; i < Math.abs(z2 - z1) - 2; i += 5) {
            int z = z1 + i * Integer.signum(z2 - z1), y = 0;
            while (!b.isAir(x, y, z) || !b.isAir(x, y + 1, z)) y++;
            if (b.isAir(x, y + 3, z) && b.isAir(x, y + 4, z)) continue;
            int top = y;
            while (b.isAir(x, top + 1, z)) top++;
            b.fill(x - 2, y, z, x - 2, top + 1, z, Blocks.SPRUCE_LOG);
            b.fill(x + 2, y, z, x + 2, top + 1, z, Blocks.SPRUCE_LOG);
            b.fill(x - 1, top + 1, z, x + 1, top + 1, z, States.axis(Blocks.STRIPPED_SPRUCE_LOG, Axis.X));
            b.set(x, top, z, States.HANGING_LANTERN);
        }
    }

    /** One low room with a door or two on every side. */
    private void lodge(Brush b) {
        b.fill(-6, -1, -4, 6, -1, 4, Blocks.SPRUCE_PLANKS);
        b.walls(-6, 0, -4, 6, 2, 4, LOGS);
        for (int x : new int[]{-6, 6}) for (int z : new int[]{-4, 4}) b.fill(x, 0, z, x, 2, z, Blocks.STRIPPED_SPRUCE_WOOD);
        for (int z : new int[]{-4, 4}) {
            b.clear(-1, 0, z, 1, 2, z);
            for (int x : new int[]{-4, 3}) b.clear(x, 1, z, x + 1, 1, z);
        }
        for (int x : new int[]{-6, 6}) b.clear(x, 0, -1, x, 2, 0);
        b.fill(-7, 3, -5, 7, 3, 5, Blocks.SPRUCE_PLANKS);
        b.fill(-7, 4, -5, 7, 4, 5, DUSTING.setValue(SnowLayerBlock.LAYERS, 2));
        b.fill(-3, 0, -1, -2, 1, 1, Blocks.STONE_BRICKS);
        b.fill(-3, 2, -1, -2, 5, 1, Blocks.STONE_BRICKS);
        b.fill(3, 0, 1, 4, 0, 2, Blocks.STRIPPED_SPRUCE_WOOD);
        b.set(3, 0, -3, Blocks.SPRUCE_PLANKS);
        for (int x : new int[]{-5, 4}) b.set(x, 2, 0, States.HANGING_LANTERN);
    }

    /** A cargo plane that came down in the snow; the hull is a way through. */
    private void plane(Brush b) {
        Paint hull = (x, y, z) -> (Math.floorMod(z, 5) == 0 ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.WHITE_CONCRETE).defaultBlockState();
        for (int z = -6; z <= 6; z++) {
            b.fill(-1, -1, z, 1, -1, z, Blocks.LIGHT_GRAY_CONCRETE);
            for (int x : new int[]{-2, 2}) b.fill(x, 0, z, x, 2, z, hull);
            b.fill(-1, 3, z, 1, 3, z, hull);
            for (int x : new int[]{-2, 2}) b.set(x, 1, z, z % 3 == 0 ? Blocks.AIR : Blocks.ORANGE_CONCRETE);
        }
        b.clear(-2, 0, 2, -2, 2, 3);
        b.clear(2, 0, -3, 2, 2, -2);
        b.fill(3, 0, 0, 8, 0, 2, Blocks.LIGHT_GRAY_CONCRETE);
        b.fill(8, 1, 0, 8, 1, 2, Blocks.ORANGE_CONCRETE);
        b.fill(-6, 0, -1, -3, 0, 1, Blocks.LIGHT_GRAY_CONCRETE);
        b.fill(0, 4, 5, 0, 6, 6, Blocks.ORANGE_CONCRETE);
        b.fill(-4, 0, 6, -3, 1, 6, Blocks.LIGHT_GRAY_CONCRETE);
        b.set(0, 2, 0, States.HANGING_LANTERN);
    }

    private void camp(Brush b) {
        Street.crates(b.at(-5, 0, 2));
        Street.pallet(b.at(3, 0, 3), Blocks.LIGHT_BLUE_WOOL);
        Street.pallet(b.at(-1, 0, -5), Blocks.WHITE_WOOL);
        tent(b.at(1, 0, -3), Blocks.ORANGE_WOOL);
        b.set(-2, 0, 0, Blocks.COBBLESTONE);
        b.set(-2, 1, 0, States.LANTERN);
        b.fill(-6, 0, -3, -4, 0, -3, States.axis(Blocks.SPRUCE_LOG, Axis.X));
    }

    static void tent(Brush b, Block wool) {
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            b.set(x, 3 - Math.abs(z - 2), z, x % 2 == 0 ? wool : Blocks.WHITE_WOOL);
            if (z == 0 || z == 4) b.set(x, 0, z, wool);
        }
    }

    /** A firing position: a low wall towards the valley (local south) with gaps, and logs behind it. */
    private void crest(Brush b) {
        for (int x = -5; x <= 5; x++) if (Math.floorMod(x, 4) != 0) b.set(x, 0, 3, Blocks.STONE_BRICKS);
        b.fill(-4, 0, -1, -2, 0, -1, States.axis(Blocks.SPRUCE_LOG, Axis.X));
        b.fill(2, 0, 0, 3, 1, 0, Blocks.STONE_BRICKS);
        b.set(3, 2, 0, States.LANTERN);
    }

    static void trunk(Brush b) {
        b.fill(0, 0, 0, 3, 0, 0, States.axis(Blocks.SPRUCE_LOG, Axis.X));
        b.fill(1, 1, 0, 2, 1, 0, DUSTING);
    }

    /** Rocks, fallen trunks and a few firs, thickest at the sides so the middle stays open to both ridges. */
    private void cover(Brush b) {
        for (int x = -30; x <= 30; x += 6)
            for (int z = -44; z <= 44; z += 6) {
                int cx = x + Noise.pick(x, 0, z, 58, 5) - 2, cz = z + Noise.pick(x, 1, z, 58, 5) - 2, y = LAND.floor(cx, cz), seed = x * 31 + z;
                if (PADS.stream().anyMatch(p -> p.covers(cx, cz)) || Math.abs(Math.abs(cx) - 18) < 4 && Math.abs(cz) > 17 || !LAND.isLevel(cx, cz, 2)
                        || arena.spawns().stream().anyMatch(s -> Math.hypot(s.x() - X - cx, s.z() - cz) < 4)) continue;
                double kind = Noise.at(x, 2, z, 58);
                boolean side = Math.abs(cx) > 24;
                if (kind < 0.4) Nature.boulder(b.at(cx, y, cz), seed, CLIFF);
                else if (kind < 0.6) trunk(b.at(cx - 1, y, cz));
                else if (side || kind > 0.92) Nature.spruce(b.at(cx, y, cz), 0, seed);
            }
    }
}
