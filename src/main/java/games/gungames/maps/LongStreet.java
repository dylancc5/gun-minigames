package games.gungames.maps;

import games.gungames.core.Arena;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static games.gungames.maps.Arenas.hill;
import static games.gungames.maps.Arenas.spot;
import static games.gungames.maps.Building.Front.BLANK;
import static games.gungames.maps.Building.Front.SHOP;
import static games.gungames.maps.Building.Front.WINDOWS;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

/** One avenue along z with a clear center line, buildings to cross through on both sides and an alley behind each row. */
final class LongStreet implements GameMap {
    private static final int X = 1000, R = 30, H = 22;
    private static final Paint WOOD = Paint.of(Blocks.SPRUCE_PLANKS).speck(Blocks.STRIPPED_SPRUCE_WOOD, 0.12);
    private static final Paint TILE = (x, y, z) -> ((x + z) % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.LIGHT_BLUE_TERRACOTTA).defaultBlockState();
    private static final Paint CONCRETE = Paint.of(Blocks.SMOOTH_STONE).speck(Blocks.STONE, 0.3).speck(Blocks.LIGHT_GRAY_CONCRETE, 0.15);

    private final Arena arena = Arenas.square("long_street", "Long Street", "Sniper sightlines", Items.SPYGLASS, X, R, H,
            spot(-26, -27, 0), spot(-27, -8, 0), spot(-27, 6, 180), spot(-27, 27, 180),
            spot(26, -27, 0), spot(27, -9, 0), spot(24, 8, 180), spot(27, 27, 180),
            spot(-19, -27, 0), spot(20, -5, 135), spot(-12, 27, 180), spot(19, 14, 180))
            .withHills(hill(0, -17), hill(0, 19), hill(-14, 17), hill(15, 11), hill(-15, -3));

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 1; }

    @Override public void build(Brush world) {
        Brush b = world.at(X, Arenas.Y, 0);
        ground(b);
        Building.surround(b, R, 4);
        laundromat(b.at(-22, 0, -29));
        diner(b.at(-22, 0, -11));
        carPark(b.at(-22, 0, 11));
        bookshop(b.at(9, 0, -29));
        garage(b.at(9, 0, -15));
        hotel(b.at(9, 0, 4));
        Building.solid(b.at(9, 0, 23), 14, 7, 2, Building.CREAM, WINDOWS, 31);
        theatre(b.at(0, 0, -R));
        roadworks(b.at(0, 0, 27));
        avenue(b);
        alleys(b);
        b.ambient(-R + 1, 0, -R + 1, R - 1, 12, R - 1, 10, 3);
        b.enclose(-R, 0, -R, R, H, R);
    }

    private void ground(Brush b) {
        b.fill(-R, -2, -R, R, -2, R, Blocks.STONE);
        b.fill(-R, -1, -R, R, -1, R, Street.ALLEY);
        b.fill(-8, -1, -R, 8, -1, R, Street.SIDEWALK);
        for (int x : new int[]{-6, 6}) b.fill(x, -1, -R, x, -1, R, Blocks.POLISHED_DEEPSLATE);
        Street.road(b, 5, -R, R);
        for (int z : new int[]{-18, 1, 18}) Street.crossing(b, 4, z);
        for (int z : new int[]{-9, 12, 26}) b.set(2, -1, z, Blocks.CHISELED_DEEPSLATE);
    }

    private void laundromat(Brush b) {
        Building.shell(b, 14, 14, 2, Building.BROWNSTONE, TILE, 2, false, WINDOWS, SHOP, WINDOWS, BLANK);
        Building.door(b.at(13, 0, 6).facing(EAST), 2, Blocks.CYAN_CONCRETE);
        Building.door(b.at(0, 0, 5).facing(WEST), 2, Blocks.POLISHED_GRANITE);
        Building.door(b.at(5, 0, 13), 2, Blocks.POLISHED_GRANITE);
        b.fill(6, 0, 1, 6, 3, 8, Blocks.LIGHT_BLUE_TERRACOTTA);
        b.clear(6, 0, 4, 6, 2, 5);
        for (int z : new int[]{2, 3, 7, 8}) washer(b.at(7, 0, z).facing(EAST));
        for (int z = 1; z < 10; z += 2) if (z != 5) washer(b.at(1, 0, z).facing(EAST));
        b.fill(9, 0, 10, 11, 0, 10, States.slabTop(Blocks.SMOOTH_QUARTZ_SLAB));
        for (int z = 2; z < 6; z++) b.set(10, 0, z, States.stair(Blocks.WARPED_STAIRS, EAST));
        Building.lanterns(b, 3, 3, 11, 11, 4, 4);
        b.sign(14, 4, 9, EAST, DyeColor.CYAN, "", "SUDS", "LAUNDRY");
    }

    private void washer(Brush b) {
        b.set(0, 0, 0, Blocks.WHITE_CONCRETE);
        b.set(0, 1, 0, Blocks.SMOOTH_QUARTZ_SLAB);
        b.put(0, 0, -1, States.plate(SOUTH));
    }

    private void diner(Brush b) {
        Building.shell(b, 14, 18, 2, Building.BRICK, TILE, 0, false, WINDOWS, SHOP, WINDOWS, WINDOWS);
        Building.door(b.at(13, 0, 3).facing(EAST), 2, Blocks.RED_CONCRETE);
        Building.door(b.at(13, 0, 14).facing(EAST), 2, Blocks.RED_CONCRETE);
        Building.door(b.at(0, 0, 9).facing(WEST), 2, Blocks.SMOOTH_STONE);
        Building.door(b.at(4, 0, 0), 2, Blocks.SMOOTH_STONE);
        Building.door(b.at(4, 0, 17), 2, Blocks.SMOOTH_STONE);
        b.fill(5, 0, 1, 5, 3, 16, Blocks.WHITE_TERRACOTTA);
        for (int z : new int[]{2, 12}) b.clear(5, 0, z, 5, 2, z + 1);
        b.fill(8, 0, 5, 8, 0, 13, States.stairTop(Blocks.POLISHED_BLACKSTONE_STAIRS, WEST));
        for (int z = 6; z < 13; z += 2) b.set(9, 0, z, Blocks.RED_NETHER_BRICK_WALL);
        b.fill(6, 0, 7, 6, 0, 11, States.slabTop(Blocks.SMOOTH_QUARTZ_SLAB));
        b.fill(6, 2, 7, 6, 2, 11, Blocks.BOOKSHELF);
        for (int z : new int[]{7, 11}) booth(b.at(11, 0, z));

        Street.stairwell(b.at(1, 0, 15), 2, 5, Blocks.SPRUCE_STAIRS);
        b.fill(3, 5, 11, 3, 5, 15, Blocks.SPRUCE_FENCE);
        b.fill(7, 5, 1, 7, 8, 16, Blocks.WHITE_TERRACOTTA);
        for (int z : new int[]{3, 8, 13}) b.clear(7, 5, z, 7, 7, z + 1);
        b.fill(8, 5, 6, 12, 8, 6, Blocks.WHITE_TERRACOTTA);
        b.clear(9, 5, 6, 10, 7, 6);
        Building.openWindows(b.at(13, 0, 0).facing(EAST), 0, 17, 5);
        Building.openWindows(b.at(0, 0, 17).facing(WEST), 0, 17, 5);
        Building.door(b.at(0, 5, 3).facing(WEST), 2, Blocks.SMOOTH_STONE);
        balcony(b.at(-1, 0, 0));
        b.fill(11, 5, 3, 11, 5, 4, States.stair(Blocks.WARPED_STAIRS, SOUTH));
        b.fill(4, 5, 6, 4, 6, 9, Blocks.BOOKSHELF);
        b.fill(10, 5, 12, 11, 5, 13, Blocks.SPRUCE_PLANKS);
        for (int y : new int[]{4, 9}) Building.lanterns(b, 3, 2, 11, 16, y, 4);
        b.sign(14, 4, 9, EAST, DyeColor.RED, "", "ROSIE'S", "DINER");
    }

    private void booth(Brush b) {
        b.fill(0, 0, -1, 1, 0, -1, States.stair(Blocks.MANGROVE_STAIRS, NORTH));
        b.set(1, 0, 0, States.slabTop(Blocks.SMOOTH_QUARTZ_SLAB));
        b.fill(0, 0, 1, 1, 0, 1, States.stair(Blocks.MANGROVE_STAIRS, SOUTH));
    }

    /** Fire escape on the alley side of the diner: x 0 and -1, door at z 2..3, stairs down to the south. */
    private void balcony(Brush b) {
        b.fill(-1, 4, 1, 0, 4, 5, States.slabTop(Blocks.SMOOTH_STONE_SLAB));
        b.fill(-2, 5, 1, -2, 5, 5, Blocks.IRON_BARS);
        b.fill(-2, 4, 1, -2, 4, 5, States.slabTop(Blocks.SMOOTH_STONE_SLAB));
        b.fill(-1, 5, 0, 0, 5, 0, Blocks.IRON_BARS);
        b.fill(-1, 4, 0, 0, 4, 0, States.slabTop(Blocks.SMOOTH_STONE_SLAB));
        Street.flight(b.at(-1, 0, 10), 2, 5, Blocks.STONE_BRICK_STAIRS);
    }

    private void carPark(Brush b) {
        Building.shell(b, 14, 19, 3, Building.TUFF, CONCRETE, 5, false, WINDOWS, WINDOWS, WINDOWS, WINDOWS);
        b.fill(0, 0, 0, 13, 3, 18, Paint.of(Blocks.AIR));
        for (int x : new int[]{0, 4, 9, 13}) for (int z : new int[]{0, 6, 12, 18}) {
            b.fill(x, 0, z, x, 3, z, Blocks.POLISHED_TUFF);
            b.set(x, 0, z, Blocks.YELLOW_CONCRETE);
        }
        b.fill(0, 4, 0, 13, 4, 18, Blocks.SMOOTH_STONE);
        for (int z = 1; z < 18; z += 3) b.fill(1, -1, z, 3, -1, z, Blocks.WHITE_CONCRETE);
        for (int z = 1; z < 18; z += 3) b.fill(10, -1, z, 12, -1, z, Blocks.WHITE_CONCRETE);
        Street.car(b.at(11, 0, 1), Street.SILVER, false);
        Street.van(b.at(2, 0, 10), Street.GREEN, true);
        Street.jersey(b.at(5, 0, 6), 4);
        Street.jersey(b.at(5, 0, 12), 3);
        b.fill(6, 0, 15, 7, 1, 16, Blocks.POLISHED_TUFF);
        b.fill(8, 0, 10, 11, 3, 11, Blocks.LIGHT_GRAY_CONCRETE);
        Building.lanterns(b, 2, 3, 12, 15, 4, 5);
        b.fill(14, 4, 7, 14, 4, 11, Blocks.BLUE_CONCRETE);
        b.sign(15, 4, 9, EAST, DyeColor.WHITE, "", "PARKING", "24 HOURS");
    }

    private void bookshop(Brush b) {
        Building.shell(b, 14, 10, 3, Building.RED, WOOD, 3, false, WINDOWS, BLANK, WINDOWS, SHOP);
        Building.door(b.at(0, 0, 6).facing(WEST), 2, Blocks.ORANGE_CONCRETE);
        Building.door(b.at(13, 0, 3).facing(EAST), 2, Blocks.POLISHED_GRANITE);
        Building.door(b.at(9, 0, 9), 2, Blocks.POLISHED_GRANITE);
        for (int x : new int[]{3, 6, 9}) b.fill(x, 0, 2, x, 1, 6, Blocks.BOOKSHELF);
        b.fill(2, 0, 1, 10, 2, 1, Blocks.BOOKSHELF);
        Building.lanterns(b, 2, 3, 12, 7, 4, 5);
        b.sign(-1, 4, 7, WEST, DyeColor.ORANGE, "", "PAGE ONE", "BOOKS");
    }

    private void garage(Brush b) {
        Building.shell(b, 14, 15, 1, Building.SLATE, CONCRETE, 1, false, BLANK, BLANK, BLANK, BLANK);
        for (int z : new int[]{2, 8}) {
            b.clear(0, 0, z, 0, 3, z + 4);
            b.fill(0, 3, z, 0, 3, z + 4, Blocks.IRON_BARS);
        }
        Building.door(b.at(13, 0, 4).facing(EAST), 2, Blocks.POLISHED_DEEPSLATE);
        Building.door(b.at(13, 0, 11).facing(EAST), 2, Blocks.POLISHED_DEEPSLATE);
        Building.door(b.at(6, 0, 0), 2, Blocks.POLISHED_DEEPSLATE);
        Street.pickup(b.at(4, 0, 2), Street.RUST, false);
        Street.pallet(b.at(8, 0, 5), Blocks.COPPER_GRATE);
        Street.crates(b.at(9, 0, 1));
        b.fill(12, 0, 1, 12, 1, 3, Blocks.POLISHED_DEEPSLATE);
        b.fill(1, 0, 13, 6, 0, 13, States.slabTop(Blocks.SPRUCE_SLAB));
        b.fill(8, 0, 8, 8, 3, 13, Blocks.POLISHED_DEEPSLATE);
        b.clear(8, 0, 12, 8, 2, 13);
        Building.lanterns(b, 3, 2, 11, 12, 4, 4);
        b.sign(-1, 4, 7, WEST, DyeColor.YELLOW, "", "AXLE'S", "GARAGE");
        Street.rooftopUnit(b.at(8, 5, 4));
        Street.sandbags(b.at(1, 5, 9).facing(WEST), 3);
        Street.flight(b.at(12, 0, 15).facing(WEST), 1, 5, Blocks.STONE_BRICK_STAIRS);
        Street.flight(b.at(12, 0, 16).facing(WEST), 1, 5, Blocks.STONE_BRICK_STAIRS);
        b.fill(6, 4, 15, 7, 4, 16, Blocks.SMOOTH_STONE);
        b.clear(6, 5, 14, 7, 6, 14);
    }

    private void hotel(Brush b) {
        Building.shell(b, 14, 15, 3, Building.OFFICE, WOOD, 4, false, WINDOWS, WINDOWS, WINDOWS, SHOP);
        Building.door(b.at(0, 0, 8).facing(WEST), 3, Blocks.CYAN_CONCRETE);
        Building.door(b.at(13, 0, 9).facing(EAST), 2, Blocks.SMOOTH_QUARTZ);
        Building.door(b.at(6, 0, 14), 2, Blocks.SMOOTH_QUARTZ);
        Building.door(b.at(9, 0, 0), 2, Blocks.SMOOTH_QUARTZ);
        b.fill(7, 0, 1, 7, 3, 13, Blocks.STRIPPED_SPRUCE_WOOD);
        for (int z : new int[]{2, 11}) b.clear(7, 0, z, 7, 2, z + 1);
        b.fill(5, 0, 5, 5, 0, 8, States.stairTop(Blocks.SMOOTH_QUARTZ_STAIRS, EAST));
        b.fill(2, 0, 11, 2, 0, 12, States.stair(Blocks.CRIMSON_STAIRS, WEST));
        b.fill(1, -1, 5, 4, -1, 8, Blocks.RED_WOOL);
        Street.stairwell(b.at(11, 0, 7), 2, 5, Blocks.SPRUCE_STAIRS);
        b.fill(10, 5, 3, 10, 5, 7, Blocks.SPRUCE_FENCE);
        b.fill(7, 5, 1, 7, 8, 13, Blocks.WHITE_TERRACOTTA);
        for (int z : new int[]{2, 6, 11}) b.clear(7, 5, z, 7, 7, z + 1);
        b.fill(1, 5, 7, 6, 8, 7, Blocks.WHITE_TERRACOTTA);
        b.clear(3, 5, 7, 4, 7, 7);
        Building.openWindows(b.at(0, 0, 14).facing(WEST), 0, 14, 5);
        Building.openWindows(b.at(13, 0, 0).facing(EAST), 0, 14, 5);
        b.fill(4, 5, 2, 5, 5, 4, Blocks.RED_WOOL);
        b.fill(4, 5, 10, 5, 5, 12, Blocks.LIGHT_BLUE_WOOL);
        for (int y : new int[]{4, 9}) Building.lanterns(b, 3, 3, 9, 11, y, 4);
        b.clear(10, 5, 0, 11, 7, 0);
        b.fill(10, 4, -4, 11, 4, -1, States.slabTop(Blocks.SPRUCE_SLAB));
        b.clear(10, 5, -5, 11, 5, -5);
        b.sign(-1, 4, 7, WEST, DyeColor.LIGHT_BLUE, "", "HOTEL", "ASTORIA");
    }

    private void theatre(Brush b) {
        b.fill(-8, 0, 0, 8, 9, 0, Paint.of(Blocks.RED_TERRACOTTA));
        for (int x : new int[]{-8, -4, 4, 8}) b.fill(x, 0, 0, x, 10, 0, Blocks.GOLD_BLOCK);
        b.fill(-3, 0, 0, 3, 2, 0, Blocks.BLACK_STAINED_GLASS);
        for (int x = -3; x <= 3; x += 2) b.fill(x, 0, 0, x, 2, 0, Blocks.POLISHED_BLACKSTONE);
        b.fill(-3, 0, -1, 3, 2, -1, States.LAMP);
        b.fill(-6, 4, 1, 6, 4, 2, States.LAMP);
        b.fill(-6, 5, 1, 6, 6, 2, Blocks.WHITE_CONCRETE);
        b.fill(-6, 7, 1, 6, 7, 2, Blocks.RED_NETHER_BRICK_SLAB);
        for (int x = -6; x <= 6; x += 3) b.fill(x, 5, 3, x, 6, 3, Blocks.RED_CONCRETE);
        for (int y = 8; y <= 14; y++) b.set(0, y, 1, y % 2 == 0 ? Blocks.YELLOW_CONCRETE.defaultBlockState() : States.LAMP);
        b.fill(-1, 8, 0, 1, 15, 0, Blocks.RED_CONCRETE);
        b.sign(-2, 6, 3, SOUTH, DyeColor.BLACK, "", "TONIGHT ONLY", "LAST STAND");
        b.sign(2, 6, 3, SOUTH, DyeColor.BLACK, "", "DOORS OPEN", "7 PM");
    }

    private void roadworks(Brush b) {
        b.fill(-5, 0, 2, 5, 1, 2, (x, y, z) -> (Math.floorMod(x + y, 2) == 0 ? Blocks.ORANGE_CONCRETE : Blocks.WHITE_CONCRETE).defaultBlockState());
        for (int x : new int[]{-5, 0, 5}) b.set(x, 2, 2, States.LANTERN);
    }

    private void avenue(Brush b) {
        Street.car(b.at(-4, 0, -27), Street.BLACK, false);
        Street.taxi(b.at(4, 0, -21), true);
        Street.jersey(b.at(-5, 0, -13), 4);
        Street.van(b.at(4, 0, -13), Street.WHITE, false);
        Street.car(b.at(-1, 0, -5).facing(EAST), Street.RED, true);
        Street.bus(b.at(-5, 0, 5), Blocks.RED_CONCRETE);
        Street.crates(b.at(3, 0, 5));
        Street.pickup(b.at(4, 0, 14), Street.TEAL, false);
        Street.sandbags(b.at(-5, 0, 22), 4);
        Street.car(b.at(4, 0, 23), Street.SILVER, true);
        for (int z : new int[]{-25, -9, 8, 23}) Street.lamp(b.at(-7, 0, z).facing(EAST));
        for (int z : new int[]{-17, -2, 16, 28}) Street.lamp(b.at(7, 0, z).facing(WEST));
        for (int z : new int[]{-19, 14, 29}) Street.tree(b.at(-7, 0, z), Blocks.OAK_LOG, Blocks.OAK_LEAVES, z);
        for (int z : new int[]{-26, -8, 21}) Street.tree(b.at(7, 0, z), Blocks.OAK_LOG, Blocks.OAK_LEAVES, z);
        Street.busStop(b.at(-7, 0, 4).facing(EAST));
        Street.hydrant(b.at(-7, 0, -14));
        Street.hydrant(b.at(7, 0, 11));
        Street.bench(b.at(7, 0, 8).facing(WEST));
    }

    private void alleys(Brush b) {
        for (int x : new int[]{-29, 23}) {
            for (int z : new int[]{-20, 0, 16}) Street.screen(b.at(x, 0, z), 4);
            for (int z : new int[]{-13, 4, 20}) Street.screen(b.at(x + 3, 0, z), 4);
        }
        Street.dumpster(b.at(-29, 0, -18), Blocks.GREEN_TERRACOTTA, Blocks.DARK_PRISMARINE_SLAB);
        Street.crates(b.at(-25, 0, -17));
        Street.pallet(b.at(-29, 0, 2), Blocks.HAY_BLOCK);
        Street.van(b.at(-24, 0, 9), Street.WHITE, false);
        Street.dumpster(b.at(-26, 0, 22), Blocks.BLUE_TERRACOTTA, Blocks.WARPED_SLAB);
        Street.crates(b.at(-18, 0, -15));
        Street.jersey(b.at(-17, 0, 9), 4);

        Street.dumpster(b.at(26, 0, -18), Blocks.BLUE_TERRACOTTA, Blocks.WARPED_SLAB);
        Street.pallet(b.at(23, 0, -22), Blocks.WHITE_WOOL);
        Street.car(b.at(28, 0, -5), Street.GREEN, false);
        Street.crates(b.at(23, 0, 0));
        Street.jersey(b.at(26, 0, 3), 4);
        Street.dumpster(b.at(23, 0, 17), Blocks.GREEN_TERRACOTTA, Blocks.DARK_PRISMARINE_SLAB);
        Street.pallet(b.at(24, 0, 23), Blocks.COPPER_GRATE);
        Street.jersey(b.at(12, 0, 20), 4);
        for (int z : new int[]{-23, -13, -2, 8, 20}) Street.wallLamp(b.at(-29, 0, z), 3);
        for (int z : new int[]{-24, -11, 1, 13, 24}) Street.wallLamp(b.at(29, 0, z), 3);
    }
}
