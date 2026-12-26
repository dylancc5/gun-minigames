package games.gungames.maps;

import games.gungames.core.Arena;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static games.gungames.maps.Arenas.spot;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;

/** A covered firing line looking north down a long walled field. */
public final class RangeMap implements GameMap {
    private static final int X = 1800, RX = 13, RZ = 50, H = 18, COUNTER = 38;
    private static final String[] DIGITS = {"####.##.##.####", ".#.##..#..#.###", "###..#####..###", "###..#.##..####", "#.##.####..#..#", "####..###..####", "####..####.####", "###..#..#..#..#", "####.#####.####", "####.####..####"};
    /** Nobody goes past the counter. */
    public static final int LINE = COUNTER + 1;
    public static final int[] DISTANCES = {10, 25, 50, 75};
    public static final double[] LANES = {-6, -3, 0, 3};
    public static final BlockPos TODAY = new BlockPos(X - 1, Arenas.Y + 3, RZ - 1), ALL_TIME = new BlockPos(X, Arenas.Y + 3, RZ - 1);

    private final Arena arena = Arenas.box("range", "Range", "", Items.TARGET, X, RX, RZ, H,
            spot(0, 41, 180), spot(-2, 41, 180), spot(2, 41, 180), spot(-7, 41, 180), spot(7, 41, 180));

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 1; }

    public double floor() { return Arenas.Y; }

    /** The ground this many blocks in front of the shooters. */
    public Vec3 at(double lane, double distance) { return new Vec3(X + 0.5 + lane, Arenas.Y, COUNTER + 2.5 - distance); }

    @Override public void build(Brush world) {
        Brush b = world.at(X, Arenas.Y, 0);
        b.fill(-RX, -2, -RZ, RX, -2, RZ, Blocks.STONE);
        b.fill(-RX, -1, -RZ, RX, -1, COUNTER, Paint.of(Blocks.GRASS_BLOCK).speck(Blocks.MOSS_BLOCK, 0.1));
        walls(b);
        for (int i = 0; i < DISTANCES.length; i++) marker(b.at(0, 0, COUNTER + 2 - DISTANCES[i]), DISTANCES[i], i % 2 == 0);
        shelter(b);
        b.ambient(-RX + 1, 0, -RZ + 1, RX - 1, 6, RZ - 1, 13, 3);
        b.enclose(-RX, 0, -RZ, RX, H, RZ);
    }

    private void walls(Brush b) {
        Paint bank = Paint.of(Blocks.STONE_BRICKS).speck(Blocks.CRACKED_STONE_BRICKS, 0.15).speck(Blocks.MOSSY_STONE_BRICKS, 0.15);
        b.walls(-RX, 0, -RZ, RX, 9, RZ, bank);
        for (int z = -RZ; z <= RZ; z += 10) for (int x : new int[]{-RX, RX}) b.fill(x, 0, z, x, 10, z, Blocks.POLISHED_DEEPSLATE);
        b.fill(-RX + 1, 0, -RZ + 1, RX - 1, 5, -RZ + 2, Blocks.HAY_BLOCK);
        for (int z = -RZ + 6; z < COUNTER; z += 10) for (int x : new int[]{-RX + 1, RX - 1}) {
            b.fill(x, 0, z, x, 2, z, Blocks.SPRUCE_FENCE);
            b.set(x, 3, z, States.LANTERN);
        }
    }

    /** A painted line across the field with its distance on a board above it, left and right in turn. */
    private void marker(Brush b, int distance, boolean left) {
        b.fill(-RX + 1, -1, 0, RX - 1, -1, 0, Blocks.WHITE_CONCRETE);
        Brush board = b.at(left ? -RX + 1 : RX - 9, 4, 0);
        for (int x : new int[]{1, 7}) board.fill(x, -4, 0, x, -1, 0, Blocks.STRIPPED_SPRUCE_LOG);
        board.fill(0, 0, 0, 8, 6, 0, Blocks.GRAY_CONCRETE);
        digit(board.at(1, 1, 0), distance / 10);
        digit(board.at(5, 1, 0), distance % 10);
    }

    private static void digit(Brush b, int n) {
        for (int row = 0; row < 5; row++) for (int x = 0; x < 3; x++) if (DIGITS[n].charAt(row * 3 + x) == '#') b.set(x, 4 - row, 0, Blocks.WHITE_CONCRETE);
    }

    private void shelter(Brush b) {
        b.fill(-RX + 1, -1, COUNTER, RX - 1, -1, RZ - 1, Blocks.SPRUCE_PLANKS);
        b.fill(-RX + 1, 0, COUNTER, RX - 1, 0, COUNTER, Blocks.SMOOTH_STONE);
        for (int x = -RX + 1; x <= RX - 1; x += 8) b.fill(x, 0, COUNTER, x, 4, COUNTER, Blocks.STRIPPED_DARK_OAK_LOG);
        b.fill(-RX + 1, 5, COUNTER, RX - 1, 5, RZ - 1, Blocks.DARK_OAK_PLANKS);
        for (int x = -9; x <= 9; x += 6) b.set(x, 4, COUNTER + 4, States.HANGING_LANTERN);
        scoreWall(b.at(-1, 0, RZ));
        b.fill(-8, 0, RZ - 1, -5, 0, RZ - 1, States.stair(Blocks.SPRUCE_STAIRS, SOUTH));
        b.fill(5, 0, RZ - 1, 8, 0, RZ - 1, States.stair(Blocks.SPRUCE_STAIRS, SOUTH));
    }

    /** Two boards side by side, three signs each, read from the north. The scores are written by the range. */
    static void scoreWall(Brush b) {
        b.fill(-1, 0, 0, 2, 4, 0, Blocks.GRAY_CONCRETE);
        for (int x : new int[]{0, 1}) for (int y : new int[]{1, 2, 3}) b.sign(x, y, -1, NORTH, DyeColor.YELLOW);
        for (int x : new int[]{0, 1}) b.set(x, 4, -1, States.LAMP);
    }
}
