package games.gungames.maps;

import games.gungames.core.Arena;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static games.gungames.maps.Arenas.spot;

/** A closed warehouse without a single lamp. Pale edges on everything make it readable by flare. The same after a half turn. */
final class BlackoutHall implements GameMap {
    private static final int X = 4400, R = 23, H = 8;
    private static final Paint FLOOR = (x, y, z) -> (Math.floorMod(x, 6) == 0 || Math.floorMod(z, 6) == 0 ? Blocks.POLISHED_ANDESITE : Blocks.GRAY_CONCRETE).defaultBlockState();
    private static final Paint WALL = (x, y, z) -> (y == 0 || y == 3 ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.STONE_BRICKS).defaultBlockState();

    private final Arena arena = Arenas.square("blackout", "Blackout Hall", "No lights", Items.BLACK_CONCRETE, X, R, H,
            spot(-20, -20, -45), spot(-7, -20, 0), spot(7, -20, 0), spot(20, -20, 45), spot(-20, -7, -90), spot(20, -7, 90),
            spot(20, 20, 135), spot(7, 20, 180), spot(-7, 20, 180), spot(-20, 20, -135), spot(20, 7, 90), spot(-20, 7, -90));

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 1; }
    @Override public boolean isDark() { return true; }

    @Override public void build(Brush world) {
        Brush b = world.at(X, Arenas.Y, 0);
        b.fill(-R, -1, -R, R, -1, R, FLOOR);
        for (int x : new int[]{-13, 0, 13}) pillar(b, x, -13);
        pillar(b, -13, 0);
        low(b, -18, -9, 5, 1);
        low(b, 6, -9, 6, 1);
        low(b, -6, -17, 1, 4);
        low(b, 16, -17, 1, 4);
        low(b, -8, -4, 1, 5);
        low(b, 3, -5, 5, 1);
        high(b, -3, -9, 5, 1);
        high(b, 17, -4, 1, 5);
        high(b, -18, -4, 4, 1);
        for (int x : new int[]{-14, 0, 14}) high(b, x, -R + 1, 1, 5);
        for (int z : new int[]{-14}) for (int x : new int[]{-R + 1, R - 5}) high(b, x, z, 5, 1);
        high(b, -R + 1, 0, 5, 1);
        high(b, 5, -6, 5, 1);
        high(b, 6, -14, 3, 1);
        high(b, -8, -14, 3, 1);
        high(b, -2, -7, 4, 1);
        pillar(b, 0, 0);
        b.mirrorHalfTurn(R, 0, H);
        b.walls(-R, 0, -R, R, H, R, WALL);
        b.fill(-R, H, -R, R, H, R, Blocks.POLISHED_DEEPSLATE);
    }

    private static void pillar(Brush b, int x, int z) {
        b.fill(x - 1, 0, z - 1, x + 1, H - 1, z + 1, Blocks.STONE_BRICKS);
        b.fill(x - 1, 0, z - 1, x + 1, 0, z + 1, Blocks.LIGHT_GRAY_CONCRETE);
    }

    private static void low(Brush b, int x, int z, int w, int d) {
        b.fill(x, 0, z, x + w - 1, 0, z + d - 1, Blocks.STONE_BRICKS);
        b.fill(x, 1, z, x + w - 1, 1, z + d - 1, Blocks.SMOOTH_STONE_SLAB);
    }

    private static void high(Brush b, int x, int z, int w, int d) {
        b.fill(x, 0, z, x + w - 1, 2, z + d - 1, Blocks.STONE_BRICKS);
        b.fill(x, 3, z, x + w - 1, 3, z + d - 1, Blocks.LIGHT_GRAY_CONCRETE);
    }
}
