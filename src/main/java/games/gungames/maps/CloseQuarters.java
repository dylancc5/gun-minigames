package games.gungames.maps;

import games.gungames.core.Arena;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

import static games.gungames.maps.Arenas.hill;
import static games.gungames.maps.Arenas.spot;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

/** An indoor mall: a two-storey atrium, a corridor ring with a gallery above it, and twelve shops that open into each other. */
final class CloseQuarters implements GameMap {
    private static final int X = 1400, R = 30, H = 14, UP = 5;

    /** Wall blocks from bottom to top plus floor, ceiling and the lamp set into the ceiling. */
    private record Theme(Paint floor, Block base, Block wall, Block trim, Block ceiling, BlockState lamp) {
        Paint walls(int y0) { return (x, y, z) -> (y == y0 ? base : y == y0 + 3 || Math.floorMod(x + z, 5) == 0 ? trim : wall).defaultBlockState(); }
    }

    private static Paint checker(Block a, Block b) { return (x, y, z) -> ((x + z) % 2 == 0 ? a : b).defaultBlockState(); }
    private static BlockState lit(Block b) { return b.defaultBlockState(); }

    private static final Theme MALL = new Theme((x, y, z) -> (Math.floorMod(x, 3) == 0 || Math.floorMod(z, 3) == 0 ? Blocks.POLISHED_DIORITE : Blocks.SMOOTH_QUARTZ).defaultBlockState(),
            Blocks.POLISHED_ANDESITE, Blocks.WHITE_CONCRETE, Blocks.CYAN_TERRACOTTA, Blocks.SMOOTH_STONE, lit(Blocks.OCHRE_FROGLIGHT));
    private static final Theme STORAGE = new Theme(Paint.of(Blocks.SMOOTH_STONE).speck(Blocks.STONE, 0.3), Blocks.YELLOW_TERRACOTTA, Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS, States.LAMP);
    private static final Theme KITCHEN = new Theme(checker(Blocks.WHITE_CONCRETE, Blocks.RED_TERRACOTTA), Blocks.RED_CONCRETE, Blocks.WHITE_TERRACOTTA, Blocks.RED_CONCRETE, Blocks.SMOOTH_QUARTZ, States.LAMP);
    private static final Theme ARCADE = new Theme(Paint.of(Blocks.BLACK_WOOL).speck(Blocks.PURPLE_WOOL, 0.2).speck(Blocks.CYAN_WOOL, 0.12), Blocks.PURPLE_CONCRETE, Blocks.BLACK_CONCRETE, Blocks.MAGENTA_CONCRETE, Blocks.BLACK_CONCRETE, lit(Blocks.PEARLESCENT_FROGLIGHT));
    private static final Theme SERVERS = new Theme(checker(Blocks.LIGHT_GRAY_CONCRETE, Blocks.POLISHED_ANDESITE), Blocks.BLUE_TERRACOTTA, Blocks.LIGHT_GRAY_CONCRETE, Blocks.BLUE_TERRACOTTA, Blocks.GRAY_CONCRETE, lit(Blocks.SEA_LANTERN));
    private static final Theme LOCKERS = new Theme(checker(Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.WHITE_CONCRETE), Blocks.CYAN_TERRACOTTA, Blocks.PRISMARINE_BRICKS, Blocks.DARK_PRISMARINE, Blocks.SMOOTH_STONE, lit(Blocks.SEA_LANTERN));
    private static final Theme CLINIC = new Theme(checker(Blocks.WHITE_CONCRETE, Blocks.SMOOTH_QUARTZ), Blocks.LIME_TERRACOTTA, Blocks.WHITE_CONCRETE, Blocks.LIGHT_GRAY_CONCRETE, Blocks.WHITE_CONCRETE, lit(Blocks.VERDANT_FROGLIGHT));
    private static final Theme PLANT = new Theme(Paint.of(Blocks.DEEPSLATE_TILES).speck(Blocks.CRACKED_DEEPSLATE_TILES, 0.2), Blocks.ORANGE_TERRACOTTA, Blocks.DEEPSLATE_BRICKS, Blocks.POLISHED_DEEPSLATE, Blocks.POLISHED_DEEPSLATE, States.LAMP);
    private static final Theme CLUB = new Theme(Paint.of(Blocks.POLISHED_BLACKSTONE), Blocks.POLISHED_BLACKSTONE, Blocks.BLUE_TERRACOTTA, Blocks.MAGENTA_CONCRETE, Blocks.BLACK_CONCRETE, lit(Blocks.PEARLESCENT_FROGLIGHT));
    private static final Theme OFFICE = new Theme(Paint.of(Blocks.GRAY_WOOL).speck(Blocks.LIGHT_GRAY_WOOL, 0.2), Blocks.DARK_OAK_PLANKS, Blocks.LIGHT_GRAY_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.WHITE_CONCRETE, lit(Blocks.SEA_LANTERN));
    private static final Theme DOCK = new Theme(Paint.of(Blocks.GRAY_CONCRETE).speck(Blocks.CYAN_TERRACOTTA, 0.1), Blocks.YELLOW_CONCRETE, Blocks.STONE_BRICKS, Blocks.SMOOTH_STONE, Blocks.LIGHT_GRAY_CONCRETE, States.LAMP);
    private static final Theme GROCERY = new Theme(checker(Blocks.SMOOTH_SANDSTONE, Blocks.WHITE_TERRACOTTA), Blocks.GREEN_TERRACOTTA, Blocks.CUT_SANDSTONE, Blocks.GREEN_CONCRETE, Blocks.SMOOTH_SANDSTONE, lit(Blocks.OCHRE_FROGLIGHT));
    private static final Theme LOUNGE = new Theme((x, y, z) -> (z % 3 == 0 ? Blocks.STRIPPED_DARK_OAK_WOOD : Blocks.DARK_OAK_PLANKS).defaultBlockState(), Blocks.DARK_OAK_PLANKS, Blocks.BROWN_TERRACOTTA, Blocks.STRIPPED_DARK_OAK_WOOD, Blocks.DARK_OAK_PLANKS, States.LAMP);

    private final Arena arena = Arenas.square("close_quarters", "Close Quarters", "Rooms and corridors", Items.IRON_DOOR, X, R, H,
            spot(-29, -28, 0), spot(0, -29, 0), spot(29, -29, 0), spot(29, 0, 90),
            spot(29, 29, 90), spot(3, 29, 180), spot(-29, 29, -90), spot(-29, 0, -90),
            spot(14, -14, 90), spot(14, 14, 180), spot(-14, UP, 14, -90), spot(-14, UP, -14, 0))
            .withHills(hill(0, 0), hill(-14, -14), hill(14, -14), hill(14, 14), hill(-14, 14));

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 1; }

    @Override public void build(Brush world) {
        Brush b = world.at(X, Arenas.Y, 0);
        Building.surround(b, R + 1, 11);
        b.fill(-R, -1, -R, R, 9, R, Blocks.STONE_BRICKS);
        rooms(b);
        atrium(b);
        doors(b);
        storage(b);
        noodleBar(b);
        arcade(b);
        servers(b);
        lockers(b);
        clinic(b);
        plant(b);
        club(b);
        office(b);
        dock(b);
        grocery(b);
        lounge(b);
        ring(b);
        roof(b);
        b.ambient(-R + 1, 0, -R + 1, R - 1, 8, R - 1, 13, 4);
        b.enclose(-R, 0, -R, R, H, R);
    }

    private void room(Brush b, int x1, int z1, int x2, int z2, int y, Theme t) {
        b.walls(x1 - 1, y, z1 - 1, x2 + 1, y + 3, z2 + 1, t.walls(y));
        b.fill(x1, y - 1, z1, x2, y - 1, z2, t.floor);
        b.fill(x1, y + 4, z1, x2, y + 4, z2, t.ceiling);
        for (int x = x1 + 2; x <= x2 - 1; x += 4) for (int z = z1 + 2; z <= z2 - 1; z += 4) b.set(x, y + 4, z, t.lamp);
        b.clear(x1, y, z1, x2, y + 3, z2);
    }

    private void rooms(Brush b) {
        room(b, -29, -29, -16, -12, UP, LOUNGE);
        room(b, 16, 12, 29, 29, UP, OFFICE);
        room(b, -29, -29, -16, -16, 0, STORAGE);
        room(b, -14, -29, -2, -16, 0, KITCHEN);
        room(b, 0, -29, 14, -16, 0, ARCADE);
        room(b, 16, -29, 29, -16, 0, SERVERS);
        room(b, 16, -14, 29, -2, 0, LOCKERS);
        room(b, 16, 0, 29, 14, 0, CLINIC);
        room(b, 16, 16, 29, 29, 0, PLANT);
        room(b, 0, 16, 14, 29, 0, CLUB);
        room(b, -14, 16, -2, 29, 0, OFFICE);
        room(b, -29, 16, -16, 29, 0, DOCK);
        room(b, -29, 0, -16, 14, 0, GROCERY);
        room(b, -29, -14, -16, -2, 0, LOUNGE);
        room(b, -14, -14, 14, 14, UP, MALL);
        room(b, -14, -14, 14, 14, 0, MALL);
    }

    /** Hollows out the middle, leaving the corridor ring below and the gallery above it. */
    private void atrium(Brush b) {
        b.walls(-11, 0, -11, 11, 3, 11, MALL.walls(0));
        b.clear(-10, 0, -10, 10, 8, 10);
        b.walls(-11, 4, -11, 11, 4, 11, Blocks.LIGHT_GRAY_CONCRETE);
        b.walls(-11, 5, -11, 11, 5, 11, Blocks.SMOOTH_QUARTZ);
        for (int c = -11; c <= 11; c += 11) for (int d = -11; d <= 11; d += 11) if (c != 0 || d != 0) b.fill(c, 5, d, c, 8, d, Blocks.QUARTZ_PILLAR);
        b.fill(-10, 9, -10, 10, 9, 10, (x, y, z) -> (Math.floorMod(x, 5) == 0 || Math.floorMod(z, 5) == 0 ? Blocks.SMOOTH_STONE : Blocks.LIGHT_BLUE_STAINED_GLASS).defaultBlockState());

        b.fill(-11, 4, -2, 11, 4, 2, Blocks.WAXED_COPPER_GRATE);
        for (int z : new int[]{-2, 2}) b.fill(-10, 5, z, 10, 5, z, Blocks.WAXED_CUT_COPPER);
        for (int x : new int[]{-11, 11}) b.clear(x, 5, -1, x, 8, 1);
        b.fill(0, 5, -2, 0, 6, -2, Blocks.WAXED_CUT_COPPER);
        b.fill(1, 5, 1, 1, 6, 2, Blocks.WAXED_CUT_COPPER);
        for (Brush h : new Brush[]{b, b.turn(Rotation.CLOCKWISE_180)}) {
            h.clear(-9, 4, -11, -7, 8, -11);
            Street.flight(h.at(-9, 0, -7), 3, 5, Blocks.SMOOTH_QUARTZ_STAIRS);
            h.fill(-9, 0, -10, -7, 0, -10, Blocks.SMOOTH_QUARTZ);
            h.fill(4, 0, -7, 6, 0, -5, Blocks.POLISHED_ANDESITE);
            Street.tree(h.at(5, 0, -6), Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, 3);
            h.fill(5, -1, -6, 5, 0, -6, Blocks.ROOTED_DIRT);
            h.fill(5, 0, -6, 5, 1, -6, Blocks.BIRCH_LOG);
            for (int x : new int[]{-5, 5}) h.fill(x, 0, -2, x, 3, -2, Blocks.QUARTZ_PILLAR);
            h.fill(-7, 0, -3, -6, 1, -3, Blocks.WHITE_CONCRETE);
            Street.bench(h.at(0, 0, -9).facing(SOUTH));
            Street.planter(h.at(-3, 0, -6), 3, Blocks.AZALEA_LEAVES);
        }
        b.walls(-2, 0, -1, 2, 2, 1, Blocks.DARK_OAK_PLANKS);
        b.fill(-1, 1, -1, 1, 1, -1, States.LAMP);
        b.fill(-1, 1, 1, 1, 1, 1, States.LAMP);
        b.fill(-1, 0, 0, 1, 2, 0, States.LAMP);
        b.fill(-2, 3, -1, 2, 3, 1, Blocks.RED_CONCRETE);
        b.sign(0, 2, -2, NORTH, DyeColor.WHITE, "", "INFO");
        b.sign(0, 2, 2, SOUTH, DyeColor.WHITE, "", "INFO");
    }

    private void gapX(Brush b, int x1, int x2, int z, int y) { b.clear(x1, y, z, x2, y + 2, z); }
    private void gapZ(Brush b, int x, int z1, int z2, int y) { b.clear(x, y, z1, x, y + 2, z2); }

    private void doors(Brush b) {
        for (Brush h : new Brush[]{b, b.turn(Rotation.CLOCKWISE_180)}) {
            gapX(h, -6, -4, -11, 0);
            gapX(h, 4, 6, -11, 0);
            gapZ(h, -11, 3, 5, 0);
            gapZ(h, -11, -5, -3, 0);
            gapX(h, -12, -10, -15, 0);
            gapX(h, 1, 3, -15, 0);
            gapX(h, 9, 11, -15, 0);
            gapZ(h, -15, -12, -10, 0);
            gapZ(h, -15, 0, 2, 0);
            gapZ(h, -15, 10, 12, 0);
            gapZ(h, -15, -28, -27, 0);
            gapZ(h, -15, -20, -19, 0);
            gapZ(h, -1, -24, -22, 0);
            gapZ(h, 15, -28, -27, 0);
            gapZ(h, 15, -19, -18, 0);
            gapX(h, -28, -27, -15, 0);
            gapX(h, -20, -19, -15, 0);
            gapX(h, -26, -25, -1, 0);
            gapX(h, -28, -27, 15, 0);
            gapX(h, -19, -18, 15, 0);
            gapZ(h, -15, -14, -13, UP);
            h.fill(-27, 0, 2, -24, 0, 2, Blocks.POLISHED_ANDESITE);
            h.fill(-27, 1, 2, -24, 1, 2, Blocks.SMOOTH_QUARTZ);
        }
    }

    // ---- shops, clockwise from the northwest corner ----

    private void rack(Brush b, int length, Block load) {
        for (int z = 0; z < length; z++) {
            boolean post = z % 3 == 0;
            b.fill(0, 0, z, 0, 2, z, post ? Blocks.STRIPPED_SPRUCE_LOG : load);
            if (!post) b.set(0, 1, z, Blocks.SPRUCE_PLANKS);
        }
    }

    private void storage(Brush b) {
        rack(b.at(-26, 0, -26), 7, Blocks.STRIPPED_OAK_WOOD);
        rack(b.at(-22, 0, -28), 7, Blocks.HAY_BLOCK);
        Street.pallet(b.at(-24, 0, -18), Blocks.WHITE_WOOL);
        Street.crates(b.at(-20, 0, -26));
        Street.stairwell(b.at(-18, 0, -17), 2, 5, Blocks.SPRUCE_STAIRS);
        b.fill(-19, 5, -21, -19, 5, -17, Blocks.DARK_OAK_FENCE);
        b.fill(-26, 5, -26, -25, 5, -22, Blocks.RED_WOOL);
        b.fill(-22, 5, -28, -22, 7, -24, Blocks.BOOKSHELF);
        b.fill(-22, 5, -19, -22, 7, -15, Blocks.BOOKSHELF);
        b.fill(-28, 5, -18, -26, 5, -18, States.stair(Blocks.CRIMSON_STAIRS, SOUTH));
        b.fill(-27, 5, -20, -27, 5, -20, States.slabTop(Blocks.DARK_OAK_SLAB));
    }

    private void noodleBar(Brush b) {
        b.fill(-9, 0, -26, -9, 0, -19, States.stairTop(Blocks.POLISHED_BLACKSTONE_STAIRS, EAST));
        for (int z = -25; z < -19; z += 2) b.set(-10, 0, z, Blocks.RED_NETHER_BRICK_WALL);
        b.fill(-6, 0, -27, -6, 2, -21, (x, y, z) -> (y == 1 ? Blocks.IRON_BLOCK : Blocks.SMOOTH_QUARTZ).defaultBlockState());
        b.fill(-13, 0, -24, -12, 0, -24, States.stair(Blocks.MANGROVE_STAIRS, NORTH));
        b.fill(-13, 0, -22, -12, 0, -22, States.stair(Blocks.MANGROVE_STAIRS, SOUTH));
        b.fill(-13, 0, -23, -13, 0, -23, States.slabTop(Blocks.SPRUCE_SLAB));
        b.fill(-4, 0, -19, -3, 1, -18, Blocks.WHITE_CONCRETE);
        b.sign(-11, 3, -14, SOUTH, DyeColor.RED, "", "NOODLE BAR");
    }

    private void arcade(Brush b) {
        Block[] screens = {Blocks.CYAN_CONCRETE, Blocks.LIME_CONCRETE, Blocks.ORANGE_CONCRETE, Blocks.PINK_CONCRETE, Blocks.YELLOW_CONCRETE};
        for (int z : new int[]{-26, -21}) for (int x = 3; x <= 12; x++) {
            if (x == 7 || x == 8) continue;
            b.set(x, 0, z, Blocks.BLACK_CONCRETE);
            b.set(x, 1, z, x % 2 == 0 ? screens[Math.floorMod(x + z, 5)] : Blocks.VERDANT_FROGLIGHT);
            b.set(x, 2, z, Blocks.PURPLE_CONCRETE);
        }
        b.fill(12, 0, -24, 13, 0, -23, Blocks.GREEN_WOOL);
        b.fill(1, 0, -18, 1, 1, -17, Blocks.MAGENTA_CONCRETE);
        b.sign(2, 3, -14, SOUTH, DyeColor.MAGENTA, "", "ARCADE");
    }

    private void servers(Brush b) {
        Paint rack = (x, y, z) -> (y == 1 && Math.floorMod(x, 3) == 0 ? Blocks.SEA_LANTERN : Noise.at(x, y, z, 9) < 0.25 ? Blocks.GRAY_CONCRETE : Blocks.BLACK_CONCRETE).defaultBlockState();
        for (int z : new int[]{-26, -23, -20}) b.fill(z == -23 ? 20 : 18, 0, z, z == -23 ? 28 : 25, 2, z, rack);
        b.fill(27, 0, -18, 28, 1, -18, Blocks.IRON_BLOCK);
    }

    private void lockers(Brush b) {
        for (int x : new int[]{20, 25}) {
            b.fill(x, 0, -12, x, 2, -7, Paint.of(Blocks.LIGHT_BLUE_CONCRETE).speck(Blocks.CYAN_CONCRETE, 0.3));
            b.fill(x + 2, 0, -11, x + 2, 0, -8, States.slabTop(Blocks.SPRUCE_SLAB));
        }
        b.fill(28, 0, -9, 28, 1, -5, Blocks.IRON_BLOCK);
        b.fill(18, 0, -4, 20, 0, -4, States.slabTop(Blocks.SPRUCE_SLAB));
        b.sign(14, 3, -3, WEST, DyeColor.CYAN, "", "GYM");
    }

    private void clinic(Brush b) {
        for (int z : new int[]{4, 9}) {
            b.fill(24, 0, z, 29, 2, z, Blocks.LIGHT_BLUE_WOOL);
            b.fill(27, 0, z + 2, 28, 0, z + 2, Blocks.WHITE_WOOL);
        }
        b.fill(20, 0, 3, 20, 2, 7, Blocks.WHITE_CONCRETE);
        b.fill(18, 0, 10, 21, 0, 10, States.stairTop(Blocks.SMOOTH_QUARTZ_STAIRS, NORTH));
        b.fill(21, 0, 11, 21, 1, 11, Blocks.LIME_TERRACOTTA);
        b.sign(14, 3, 2, WEST, DyeColor.LIME, "", "CLINIC");
    }

    private void plant(Brush b) {
        for (int z : new int[]{18, 24}) {
            b.fill(22, 0, z, 25, 1, z + 2, Blocks.WAXED_CUT_COPPER);
            b.fill(22, 2, z, 25, 2, z + 2, Blocks.WAXED_COPPER_GRATE);
            b.fill(23, 3, z + 1, 24, 3, z + 1, Blocks.WAXED_COPPER_BLOCK);
        }
        b.fill(28, 0, 19, 28, 2, 25, (x, y, z) -> (z % 2 == 0 ? Blocks.WAXED_OXIDIZED_COPPER : Blocks.POLISHED_DEEPSLATE).defaultBlockState());
        Street.stairwell(b.at(18, 0, 17).turn(Rotation.CLOCKWISE_180), 2, 5, Blocks.STONE_BRICK_STAIRS);
        b.fill(19, 5, 17, 19, 5, 21, Blocks.IRON_BARS);
        for (int z : new int[]{17, 22}) {
            b.fill(23, 5, z, 27, 5, z, Blocks.LIGHT_GRAY_CONCRETE);
            b.fill(23, 6, z, 27, 6, z, Blocks.CYAN_STAINED_GLASS_PANE);
            b.fill(24, 5, z + 1, 26, 5, z + 1, States.slabTop(Blocks.BIRCH_SLAB));
        }
        b.fill(20, 5, 25, 20, 7, 28, Blocks.BOOKSHELF);
    }

    private void club(Brush b) {
        Block[] tiles = {Blocks.PEARLESCENT_FROGLIGHT, Blocks.PURPLE_CONCRETE, Blocks.MAGENTA_CONCRETE, Blocks.BLUE_CONCRETE};
        b.fill(4, -1, 19, 10, -1, 25, (x, y, z) -> tiles[(x + 2 * z) % 4].defaultBlockState());
        b.fill(5, 0, 27, 9, 0, 27, States.stairTop(Blocks.POLISHED_BLACKSTONE_STAIRS, SOUTH));
        b.fill(4, 0, 28, 4, 2, 29, Blocks.BLACK_CONCRETE);
        b.fill(10, 0, 28, 10, 2, 29, Blocks.BLACK_CONCRETE);
        for (int x : new int[]{4, 10}) b.fill(x, 0, 21, x, 2, 23, Blocks.BLACK_STAINED_GLASS);
        b.fill(12, 0, 18, 12, 0, 22, States.stairTop(Blocks.CRIMSON_STAIRS, EAST));
        b.fill(1, 0, 23, 2, 0, 23, States.stair(Blocks.WARPED_STAIRS, SOUTH));
        b.sign(11, 3, 14, NORTH, DyeColor.PURPLE, "", "CLUB ZERO");
    }

    private void office(Brush b) {
        for (int z : new int[]{19, 25}) for (int x : new int[]{-12, -7}) {
            b.fill(x, 0, z, x + 2, 0, z, Blocks.LIGHT_GRAY_CONCRETE);
            b.fill(x, 1, z, x + 2, 2, z, Blocks.CYAN_STAINED_GLASS);
            b.fill(x, 0, z + 1, x + 1, 0, z + 1, States.slabTop(Blocks.BIRCH_SLAB));
        }
        b.fill(-9, 0, 21, -9, 2, 23, Blocks.BOOKSHELF);
        b.fill(-4, 0, 21, -4, 1, 22, Blocks.WHITE_CONCRETE);
    }

    private void dock(Brush b) {
        Street.van(b.at(-26, 0, 20), Street.WHITE, true);
        Street.crates(b.at(-21, 0, 25));
        Street.pallet(b.at(-19, 0, 21), Blocks.COPPER_GRATE);
        Street.pallet(b.at(-22, 0, 19), Blocks.STRIPPED_OAK_WOOD);
        b.fill(-24, -1, 18, -24, -1, 28, Blocks.YELLOW_CONCRETE);
        b.fill(-28, 0, 30, -23, 3, 30, (x, y, z) -> (y % 2 == 0 ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.IRON_BLOCK).defaultBlockState());
    }

    private void grocery(Brush b) {
        Paint food = Paint.of(Blocks.SPRUCE_PLANKS).speck(Blocks.MELON, 0.15).speck(Blocks.HAY_BLOCK, 0.15).speck(Blocks.PUMPKIN, 0.15).speck(Blocks.HONEYCOMB_BLOCK, 0.15);
        for (int x : new int[]{-26, -22}) b.fill(x, 0, 4, x, 2, 11, food);
        b.fill(-19, 0, 5, -19, 0, 8, States.stairTop(Blocks.DARK_OAK_STAIRS, EAST));
        b.fill(-28, 0, 7, -28, 0, 9, Blocks.MELON);
        b.sign(-14, 3, 11, EAST, DyeColor.LIME, "", "MINI MART");
    }

    private void lounge(Brush b) {
        b.fill(-25, 0, -13, -25, 2, -9, Blocks.BOOKSHELF);
        b.fill(-22, 0, -7, -18, 0, -7, States.stairTop(Blocks.DARK_OAK_STAIRS, SOUTH));
        b.fill(-22, 0, -10, -20, 0, -10, States.stair(Blocks.MANGROVE_STAIRS, NORTH));
        b.fill(-28, 0, -7, -28, 0, -5, States.stair(Blocks.MANGROVE_STAIRS, WEST));
        b.fill(-25, 0, -5, -25, 2, -4, Blocks.BOOKSHELF);
        b.sign(-14, 3, -12, EAST, DyeColor.ORANGE, "", "THE SNUG", "COFFEE");
    }

    /** Vending machines and pillars that break up the long sides of the corridor and the gallery. */
    private void ring(Brush b) {
        Block[] art = {Blocks.ORANGE_GLAZED_TERRACOTTA, Blocks.CYAN_GLAZED_TERRACOTTA, Blocks.MAGENTA_GLAZED_TERRACOTTA, Blocks.YELLOW_GLAZED_TERRACOTTA};
        for (int turn = 0; turn < 4; turn++) {
            Brush s = Street.quarter(b, turn);
            for (int y : new int[]{0, UP}) {
                mural(s.at(-7, y + 1, -15), art[turn]);
                mural(s.at(5, y + 1, -15), art[(turn + 1) % 4]);
                mural(s.at(0, 1, -11), art[(turn + 2) % 4]);
            }
            Block paint = turn % 2 == 0 ? Blocks.RED_CONCRETE : Blocks.LIGHT_BLUE_CONCRETE;
            s.fill(-8, 0, -14, -8, 1, -13, paint);
            s.fill(-8, 2, -14, -8, 2, -13, Blocks.WHITE_CONCRETE);
            s.fill(7, 0, -13, 7, 2, -12, Blocks.QUARTZ_PILLAR);
            s.fill(-5, UP, -14, -5, UP + 2, -13, Blocks.QUARTZ_PILLAR);
            s.fill(5, UP, -13, 5, UP + 1, -12, States.leaves(Blocks.AZALEA_LEAVES));
            s.fill(5, UP, -13, 5, UP, -12, Blocks.POLISHED_ANDESITE);
            s.fill(-10, UP, -13, -10, UP + 2, -12, Blocks.LIGHT_GRAY_CONCRETE);
            s.fill(-13, UP, -10, -12, UP + 2, -10, Blocks.LIGHT_GRAY_CONCRETE);
        }
    }

    /** Tiles set into a wall, 2x2, skipping doorways. */
    private void mural(Brush b, Block tile) {
        for (int x = 0; x < 2; x++) for (int y = 0; y < 2; y++) if (!b.isAir(x, y, 0)) b.set(x, y, 0, tile);
    }

    private void roof(Brush b) {
        b.fill(-R, 10, -R, R, 10, R, Paint.of(Blocks.LIGHT_GRAY_CONCRETE).speck(Blocks.STONE, 0.2));
        b.clear(-11, 10, -11, 11, 10, 11);
        b.walls(-11, 10, -11, 11, 11, 11, Blocks.SMOOTH_QUARTZ);
        b.walls(-R, 10, -R, R, 11, R, Blocks.SMOOTH_STONE);
        for (int[] u : new int[][]{{-24, -24}, {-6, -23}, {8, -25}, {22, -20}, {24, -6}, {21, 8}, {24, 24}, {5, 21}, {-10, 25}, {-24, 20}, {-22, 4}, {-25, -8}}) Street.rooftopUnit(b.at(u[0], 11, u[1]));
        for (int[] u : new int[][]{{-14, -20}, {16, 16}}) Street.waterTower(b.at(u[0], 11, u[1]));
    }
}
