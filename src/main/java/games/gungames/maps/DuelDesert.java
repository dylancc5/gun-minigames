package games.gungames.maps;

import games.gungames.core.Arena;
import games.gungames.maps.Terrain.Pad;
import games.gungames.maps.Terrain.Ridge;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static games.gungames.maps.Arenas.spot;

/** A sandy hollow with a ruined gate on a rise in the middle and rocks out to both sides. Only the northern half is drawn. */
final class DuelDesert implements GameMap {
    private static final int X = 2250, R = 20, H = 22, REACH = 30;
    private static final Pad GATE = new Pad(0, 0, 4, 5), NORTH = new Pad(0, -17, 2, 2), SOUTH = new Pad(0, 17, 2, 2);
    private static final List<Ridge> RIDGES = Terrain.twins(new Ridge(-2, -12, 3, -12, 1.8, 6), new Ridge(-12, -6, -11, -3, 2, 6), new Ridge(12, -10, 14, -9, 1.8, 5), new Ridge(-20, -13, -15, -14, 1.7, 7));
    private static final Terrain LAND = new Terrain(REACH, DuelDesert::ground, 7, List.of(GATE, NORTH, SOUTH), DuelDesert::rock);

    private final Arena arena = Arenas.square("duel_desert", "Desert Gate", "Open duel", Items.DEAD_BUSH, X, R, H, spot(0, 2, -17, 0), spot(0, 2, 17, 180));

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 1; }

    private static double ground(int x, int z) { return 1.4 + Terrain.even(x, z, 9, 61) * 2.4; }

    private static double rock(int x, int z) {
        double edge = Math.max(Math.abs(x), Math.abs(z)) - R + Terrain.even(x, z, 6, 62) * 4 - 1.6;
        if (edge > 0 || Math.max(Math.abs(x), Math.abs(z)) >= R) return 11 + Terrain.even(x, z, 8, 63) * 6 + Math.max(0, edge) * 0.6;
        return Terrain.highest(RIDGES, x, z);
    }

    @Override public void build(Brush world) {
        Brush b = world.at(X, Arenas.Y, 0);
        LAND.build(b, DesertCanyon.SAND, Paint.of(Blocks.SANDSTONE), DesertCanyon.STEP, DesertCanyon.STRATA, Paint.of(Blocks.ORANGE_TERRACOTTA).speck(Blocks.TERRACOTTA, 0.3));
        half(b);
        b.mirrorHalfTurn(REACH, -5, H + 2);
        b.enclose(-R, 0, -R, R, H, R);
    }

    private void half(Brush b) {
        Brush g = b.at(0, (int) GATE.h(), 0);
        g.fill(-4, -1, -4, 4, -1, 0, DesertCanyon.BLOCKS);
        for (int x : new int[]{-3, 3}) {
            g.fill(x, 0, -1, x, 4, 0, DesertCanyon.BLOCKS);
            g.fill(x, 0, -4, x, x < 0 ? 2 : 1, -4, Blocks.CUT_SANDSTONE);
        }
        g.fill(-3, 5, -1, 3, 5, 0, DesertCanyon.BLOCKS);
        g.fill(-2, 0, -2, 0, 1, -2, DesertCanyon.BLOCKS);
        g.set(-3, 5, 0, Blocks.CHISELED_SANDSTONE);
        g.set(-2, 4, 0, States.HANGING_LANTERN);
        rubble(b, 7, -5, 4);
        rubble(b, -7, -12, 3);
        rubble(b, 15, -2, 3);
        Nature.boulder(b.at(-17, LAND.floor(-17, -8), -8), 7, DesertCanyon.STRATA);
        Nature.boulder(b.at(8, LAND.floor(8, -15), -15), 12, DesertCanyon.STRATA);
        for (int[] p : new int[][]{{-9, -16}, {5, -8}, {17, -6}, {-6, -5}}) if (!LAND.isRock(p[0], p[1])) b.put(p[0], LAND.floor(p[0], p[1]), p[1], Blocks.DEAD_BUSH.defaultBlockState());
        b.ambient(-R + 1, 0, -R + 1, R - 1, H - 4, 0, 13, 3);
    }

    private static void rubble(Brush b, int x, int z, int length) {
        for (int i = 0; i < length; i++) b.fill(x + i, LAND.floor(x + i, z) - 1, z, x + i, LAND.floor(x + i, z) + (i % 3 == 0 ? 1 : 0), z, DesertCanyon.ADOBE);
    }
}
