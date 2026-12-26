package games.gungames.maps;

import games.gungames.core.Arena;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;

import static games.gungames.maps.Arenas.spot;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

/** A high-rise roof: a lift room with a climbable top in the middle and machinery on both sides. Only the northern half is drawn. */
final class DuelRooftop implements GameMap {
    private static final int X = 2000, R = 15, H = 16;
    private static final Paint DECK = (x, y, z) -> (Math.floorMod(z, 3) == 0 ? Blocks.STRIPPED_SPRUCE_WOOD : Blocks.SPRUCE_PLANKS).defaultBlockState();
    private static final Paint PANELS = (x, y, z) -> (y == 0 ? Blocks.POLISHED_DEEPSLATE : y == 3 ? Blocks.DEEPSLATE_TILES : Math.floorMod(x + z, 4) == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.ORANGE_TERRACOTTA).defaultBlockState();

    private final Arena arena = Arenas.square("duel_rooftop", "Rooftop", "High-rise duel", Items.FEATHER, X, R, H, spot(0, -13, 0), spot(0, 13, 180));

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 1; }

    @Override public void build(Brush world) {
        Brush b = world.at(X, Arenas.Y, 0);
        Building.skyline(b, R, 5);
        Building.solid(b.at(-R, -41, -R), 2 * R + 1, 2 * R + 1, 8, Building.OFFICE, Building.Front.WINDOWS, 3);
        b.clear(-R, -1, -R, R, H, R);
        half(b);
        b.mirrorHalfTurn(R, -1, H);
        b.enclose(-R, 0, -R, R, H, R);
    }

    private void half(Brush b) {
        b.fill(-R, -1, -R, R, -1, 0, Paint.of(Blocks.LIGHT_GRAY_CONCRETE).speck(Blocks.STONE, 0.25).speck(Blocks.POLISHED_ANDESITE, 0.08));
        b.walls(-R, 0, -R, R, 0, R, Blocks.SMOOTH_QUARTZ);
        b.fill(-7, -1, -5, 7, -1, 0, Paint.of(Blocks.GRAY_CONCRETE).speck(Blocks.CYAN_TERRACOTTA, 0.1));
        b.fill(-7, -1, -5, 7, -1, -5, Blocks.YELLOW_CONCRETE);
        for (int x : new int[]{-7, 7}) b.fill(x, -1, -5, x, -1, 0, Blocks.YELLOW_CONCRETE);
        for (int x : new int[]{-15, -10, -5, 5, 10, 15}) {
            b.set(x, 1, -R, Blocks.POLISHED_BLACKSTONE_WALL);
            b.set(x, 2, -R, States.LANTERN);
        }

        b.walls(-5, 0, -3, 5, 3, 3, PANELS);
        b.fill(-4, -1, -2, 4, -1, 2, Blocks.POLISHED_DEEPSLATE);
        b.fill(-5, 3, -3, 5, 3, 3, Blocks.DEEPSLATE_TILES);
        b.set(0, 3, 0, Blocks.SEA_LANTERN);
        b.clear(-3, 0, -3, -2, 2, -3);
        b.clear(-5, 0, 0, -5, 2, 0);
        b.clear(-5, 0, -1, -5, 2, -1);
        b.fill(0, 0, -2, 0, 2, 0, Blocks.IRON_BLOCK);
        b.fill(2, 0, -2, 3, 1, -2, Blocks.WAXED_CUT_COPPER);
        b.set(-3, 2, -1, States.light(12));
        b.sign(-4, 2, -4, NORTH, DyeColor.WHITE, "", "LIFT ROOM");
        b.fill(1, 4, -3, 5, 4, -3, Blocks.IRON_BARS);
        b.fill(2, 4, -1, 3, 4, -1, Blocks.SMOOTH_STONE);
        b.fill(0, 4, 0, 0, 6, 0, Blocks.IRON_BLOCK);
        b.fill(0, 7, 0, 0, 10, 0, Blocks.IRON_BARS);
        b.set(0, 11, 0, Blocks.REDSTONE_BLOCK);
        Street.flight(b.at(-6, 0, -4).turn(Rotation.CLOCKWISE_180), 2, 4, Blocks.DEEPSLATE_TILE_STAIRS);

        Street.waterTower(b.at(8, 0, -13));
        b.set(10, 3, -11, States.HANGING_LANTERN);
        cooler(b.at(-12, 0, -11));
        cooler(b.at(9, 0, -4));
        Street.rooftopUnit(b.at(-4, 0, -9));
        solar(b.at(2, 0, -8));
        solar(b.at(-13, 0, -8));
        b.fill(-14, -1, -3, -9, -1, 0, DECK);
        Street.planter(b.at(-14, 0, -2), 3, Blocks.AZALEA_LEAVES);
        b.fill(-9, 0, -1, -9, 0, 0, States.stair(Blocks.WARPED_STAIRS, WEST));
        b.fill(4, 0, -11, 5, 1, -11, Blocks.WHITE_CONCRETE);
        b.set(4, 2, -11, Blocks.SMOOTH_QUARTZ_SLAB);
        b.set(5, 2, -11, Blocks.SMOOTH_QUARTZ_SLAB);
        Street.lamp(b.at(-7, 0, -12).facing(SOUTH));
        Street.lamp(b.at(13, 0, -6).facing(WEST));
        b.ambient(-R + 1, 0, -R + 1, R - 1, 8, 0, 11, 3);
        b.set(1, 1, -14, States.light(11));
    }

    /** Tilted panel on a rack, waist high. */
    private void solar(Brush b) {
        b.fill(0, 0, 0, 3, 0, 0, Blocks.SMOOTH_STONE_SLAB);
        b.fill(0, 0, 1, 3, 0, 1, States.stair(Blocks.DARK_PRISMARINE_STAIRS, SOUTH));
        b.fill(0, 0, 2, 3, 0, 2, Blocks.POLISHED_DEEPSLATE);
        b.fill(0, 1, 2, 3, 1, 2, Blocks.DARK_PRISMARINE_SLAB);
    }

    /** Cooling tower 3x3 and three high: full cover. */
    private void cooler(Brush b) {
        b.fill(0, 0, 0, 2, 1, 2, (x, y, z) -> (x == 1 || z == 1 ? Blocks.LIGHT_GRAY_TERRACOTTA : Blocks.SMOOTH_STONE).defaultBlockState());
        b.fill(0, 2, 0, 2, 2, 2, Blocks.WAXED_COPPER_GRATE);
        b.fill(0, 3, 0, 2, 3, 2, Blocks.SMOOTH_STONE_SLAB);
        b.set(1, 1, -1, States.plate(SOUTH));
        b.set(-1, 1, 1, States.plate(EAST));
    }
}
