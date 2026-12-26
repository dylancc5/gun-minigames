package games.gungames.maps;

import games.gungames.core.Arena;
import games.gungames.maps.Terrain.Pad;
import games.gungames.maps.Terrain.Ridge;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static games.gungames.maps.Arenas.spot;

/** Two low crests facing each other over a frozen stream. Only the northern half is drawn. */
final class DuelSnow implements GameMap {
    private static final int X = 2350, R = 20, H = 24, REACH = 30;
    private static final Pad NORTH = new Pad(0, -17, 3, 2), SOUTH = new Pad(0, 17, 3, 2);
    private static final List<Ridge> RIDGES = Terrain.twins(new Ridge(-2, -11, 2, -11, 1.7, 8), new Ridge(-13, -4, -11, -5, 1.8, 5), new Ridge(8, -5, 9, -4, 1.7, 5), new Ridge(20, -14, 15, -13, 1.7, 8));
    private static final Terrain LAND = new Terrain(REACH, DuelSnow::ground, 5, List.of(NORTH, SOUTH), DuelSnow::rock);

    private final Arena arena = Arenas.square("duel_snow", "Frozen Pass", "Open duel", Items.SNOWBALL, X, R, H, spot(0, 3, -17, 0), spot(0, 3, 17, 180));

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 1; }

    private static double stream(double x) { return 3 * Math.sin(x * Math.PI / 20); }

    private static double ground(int x, int z) {
        double off = Math.abs(z - stream(x)), out = Math.abs(z);
        return Mth.lerp(Mth.smoothstep(Mth.clamp((off - 1.5) / 9, 0, 1)), 1, 4.2 + Terrain.even(x, z, 8, 64) * 1.6) - Mth.clamp((out - 12) / 4, 0, 1);
    }

    private static double rock(int x, int z) {
        double edge = Math.max(Math.abs(x), Math.abs(z)) - R + Terrain.even(x, z, 6, 65) * 4 - 1.6;
        if (edge > 0 || Math.max(Math.abs(x), Math.abs(z)) >= R) return 12 + Terrain.even(x, z, 8, 66) * 7 + Math.max(0, edge) * 0.9;
        return Terrain.highest(RIDGES, x, z);
    }

    @Override public void build(Brush world) {
        Brush b = world.at(X, Arenas.Y, 0);
        LAND.build(b, (x, y, z) -> (Math.abs(z - stream(x)) < 1.6 && LAND.feet(x, z) == y + 1 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK).defaultBlockState(),
                Paint.of(Blocks.STONE), SnowyValley.STEP, SnowyValley.CLIFF, SnowyValley.SNOW);
        half(b);
        b.mirrorHalfTurn(REACH, -5, H + 6);
        b.enclose(-R, 0, -R, R, H, R);
    }

    private void half(Brush b) {
        Nature.boulder(b.at(1, LAND.floor(1, -5), -5), 5, SnowyValley.CLIFF);
        Nature.boulder(b.at(-7, LAND.floor(-7, -11), -11), 9, SnowyValley.CLIFF);
        SnowyValley.trunk(b.at(6, LAND.floor(6, -10), -10));
        SnowyValley.trunk(b.at(-16, LAND.floor(-16, -9), -9));
        Nature.spruce(b.at(12, LAND.floor(12, -9), -9), 0, 3);
        Nature.spruce(b.at(-10, LAND.floor(-10, -15), -15), 0, 6);
        Brush lamp = b.at(5, LAND.floor(5, -17), -17);
        lamp.set(0, 0, 0, Blocks.COBBLESTONE);
        lamp.set(0, 1, 0, States.LANTERN);
        b.put(18, LAND.floor(18, -18) + 1, -18, States.light(12));
        b.ambient(-R + 1, 0, -R + 1, R - 1, H - 4, 0, 14, 3);
    }
}
