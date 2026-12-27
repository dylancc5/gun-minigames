package games.gungames.maps;

import games.gungames.core.Arena;
import games.gungames.core.Mode;
import games.gungames.core.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

/** Roof garden above the city: a row of game stations to the north, a lounge under a pergola to the south. */
public final class LobbyMap implements GameMap {
    private static final int Y = 64, Z = -9, R = 12, W = 14, H = 10;

    private record Station(Block panel, Block dark, Block emblem, String line1, String line2) { }

    private final Arena arena = new Arena("lobby", "Lobby", "", Items.COMPASS, new AABB(-W, Y - 1, -R, W + 1, Y + H, R + 1),
            List.of(new Spot(0.5, Y, -0.5, 180), new Spot(-1.5, Y, 0.5, 180), new Spot(2.5, Y, 0.5, 180), new Spot(-3.5, Y, -0.5, 180), new Spot(4.5, Y, -0.5, 180)));

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 8; }

    public static final BlockPos TODAY = new BlockPos(8, Y + 3, 10), ALL_TIME = new BlockPos(9, Y + 3, 10), NEWS = new BlockPos(-9, Y + 4, 10);

    public boolean isRangeDoor(BlockPos p) { return Math.abs(p.getX() - 12) <= 1 && p.getZ() >= 10 && p.getZ() <= 11 && p.getY() >= Y && p.getY() <= Y + 3; }

    private static int buttonX(Mode m) { return -12 + m.ordinal() * 3; }

    /** The mode whose panel, sign or button is at this position. */
    public @Nullable Mode modeAt(BlockPos pos) {
        for (Mode m : Mode.values()) {
            if (Math.abs(pos.getX() - buttonX(m)) <= 1 && pos.getZ() >= Z && pos.getZ() <= Z + 1 && pos.getY() >= Y && pos.getY() <= Y + 3) return m;
        }
        return null;
    }

    private static Station station(Mode m) {
        return switch (m) {
            case BATTLE_ROYALE -> new Station(Blocks.PURPLE_CONCRETE, Blocks.PURPLE_TERRACOTTA, Blocks.AMETHYST_BLOCK, "BATTLE", "ROYALE");
            case TEAM_DEATHMATCH -> new Station(Blocks.RED_CONCRETE, Blocks.RED_TERRACOTTA, Blocks.REDSTONE_BLOCK, "TEAM", "DEATHMATCH");
            case FREE_FOR_ALL -> new Station(Blocks.ORANGE_CONCRETE, Blocks.ORANGE_TERRACOTTA, Blocks.COPPER_BLOCK, "FREE", "FOR ALL");
            case GUN_GAME -> new Station(Blocks.YELLOW_CONCRETE, Blocks.YELLOW_TERRACOTTA, Blocks.GOLD_BLOCK, "GUN", "GAME");
            case KING_OF_THE_HILL -> new Station(Blocks.LIGHT_BLUE_CONCRETE, Blocks.CYAN_TERRACOTTA, Blocks.DIAMOND_BLOCK, "KING OF", "THE HILL");
            case ONE_IN_THE_CHAMBER -> new Station(Blocks.WHITE_CONCRETE, Blocks.WHITE_TERRACOTTA, Blocks.IRON_BLOCK, "ONE IN THE", "CHAMBER");
            case KILL_TAGS -> new Station(Blocks.PINK_CONCRETE, Blocks.PINK_TERRACOTTA, Blocks.CHERRY_PLANKS, "KILL", "TAGS");
            case BLACKOUT -> new Station(Blocks.BLACK_CONCRETE, Blocks.BLACK_TERRACOTTA, Blocks.OBSIDIAN, "BLACKOUT", "");
            case CHALLENGE -> new Station(Blocks.LIME_CONCRETE, Blocks.GREEN_TERRACOTTA, Blocks.EMERALD_BLOCK, "1v1", "CHALLENGE");
        };
    }

    @Override public void build(Brush world) {
        Brush b = world.at(0, Y, 0);
        Building.skyline(b, R, 12);
        Building.solid(b.at(-W, -41, -R), 2 * W + 1, 2 * R + 1, 8, Building.OFFICE, Building.Front.WINDOWS, 6);
        b.clear(-W, -1, -R, W, H, R);
        deck(b);
        for (Mode m : Mode.values()) booth(b.at(buttonX(m), 0, Z), station(m));
        canopy(b);
        lounge(b);
        garden(b);
        rangeDoor(b);
        newsWall(b.at(-9, 0, 11));
        b.ambient(-W + 1, 0, -R + 4, W - 1, 5, R - 1, 11, 4);
        b.enclose(-W, 0, -R, W, H, R);
    }

    private void deck(Brush b) {
        b.fill(-W, -1, -R, W, -1, R, (x, y, z) -> (Math.floorMod(x, 4) == 2 || Math.floorMod(z, 4) == 2 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE).defaultBlockState());
        b.walls(-W, 0, -R, W, 0, R, Blocks.SMOOTH_QUARTZ);
        b.fill(-W, 1, R, W, 1, R, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE);
        for (int x : new int[]{-W, W}) b.fill(x, 1, -R + 6, x, 1, R, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE);
        for (int x = -W; x <= W; x += 7) for (int z = -R; z <= R; z += 6) if (Math.abs(x) == W || z == R) b.set(x, 1, z, Blocks.SMOOTH_QUARTZ);
    }

    private void booth(Brush s, Station t) {
        s.fill(-1, 0, 0, 1, 3, 0, t.panel);
        s.fill(-1, 0, 0, 1, 0, 0, t.dark);
        s.set(0, 1, 0, t.emblem);
        s.set(0, 1, 1, Blocks.POLISHED_BLACKSTONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, SOUTH));
        s.sign(0, 2, 1, SOUTH, DyeColor.WHITE, "", t.line1, t.line2);
        s.fill(-1, -1, 1, 1, -1, 4, t.panel);
        s.fill(-1, -1, 5, 1, -1, 5, t.dark);
        s.set(0, 4, 1, States.LAMP);
        s.set(0, 3, 2, States.light(12));
    }

    private void canopy(Brush b) {
        b.fill(-W + 1, 0, -R + 1, W - 1, 3, Z - 1, Blocks.POLISHED_DEEPSLATE);
        for (int x : new int[]{-W + 1, W - 1}) {
            b.fill(x, 0, Z, x, 3, Z + 1, Blocks.STRIPPED_DARK_OAK_LOG);
            b.fill(x, 0, Z + 2, x, 0, Z + 2, Blocks.POLISHED_BLACKSTONE_WALL);
            b.set(x, 1, Z + 2, States.LANTERN);
        }
        for (int x = -W + 1; x < W; x++) {
            if (Math.floorMod(x, 3) != 0) b.set(x, 4, Z + 1, Blocks.DARK_OAK_PLANKS);
            b.set(x, 4, Z + 2, States.stair(Blocks.DARK_OAK_STAIRS, NORTH));
            b.set(x, 5, Z + 1, States.leaves(Noise.at(x, 0, 0, 3) < 0.3 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
        }
        for (int x : new int[]{-W + 1, W - 1}) b.set(x, 4, Z + 1, Blocks.DARK_OAK_PLANKS);
        b.fill(-W + 1, 4, -R + 1, W - 1, 4, Z, Blocks.DARK_OAK_PLANKS);
    }

    /** Wooden terrace with sofas around a low table, under beams with hanging lanterns. */
    private void lounge(Brush b) {
        b.fill(-6, 0, 6, 6, 0, R - 1, (x, y, z) -> (Math.floorMod(x, 3) == 0 ? Blocks.STRIPPED_SPRUCE_WOOD : Blocks.SPRUCE_PLANKS).defaultBlockState());
        b.fill(-6, 0, 5, 6, 0, 5, Blocks.SPRUCE_SLAB);
        for (int x : new int[]{-6, 6}) for (int z : new int[]{6, R - 1}) b.fill(x, 1, z, x, 4, z, Blocks.STRIPPED_DARK_OAK_LOG);
        for (int z : new int[]{6, R - 1}) b.fill(-7, 5, z, 7, 5, z, States.axis(Blocks.STRIPPED_DARK_OAK_LOG, Axis.X));
        for (int x = -6; x <= 6; x += 2) b.fill(x, 6, 5, x, 6, R - 1, Blocks.DARK_OAK_SLAB);
        for (int x : new int[]{-3, 0, 3}) {
            b.fill(x, 5, 8, x, 5, 8, Blocks.CHAIN);
            b.set(x, 6, 8, Blocks.DARK_OAK_PLANKS);
            b.set(x, 4, 8, States.HANGING_LANTERN);
        }
        b.fill(-3, 1, 10, 3, 1, 10, States.stair(Blocks.WARPED_STAIRS, SOUTH));
        b.fill(-4, 1, 8, -4, 1, 9, States.stair(Blocks.WARPED_STAIRS, WEST));
        b.fill(4, 1, 8, 4, 1, 9, States.stair(Blocks.WARPED_STAIRS, EAST));
        b.fill(-1, 1, 8, 1, 1, 8, States.slabTop(Blocks.DARK_OAK_SLAB));
        b.set(-1, 2, 8, States.LANTERN);
        Street.planter(b.at(-5, 1, R - 1), 11, Blocks.OAK_LEAVES);
    }

    /** The way to the shooting range, with the high scores next to it. */
    private void rangeDoor(Brush b) {
        booth(b.at(12, 0, 11).facing(SOUTH), new Station(Blocks.GRAY_CONCRETE, Blocks.BLACK_CONCRETE, Blocks.TARGET, "SHOOTING", "RANGE"));
        RangeMap.scoreWall(b.at(8, 0, 11));
    }

    private void newsWall(Brush b) {
        b.fill(-1, 0, 0, 1, 5, 0, Blocks.GRAY_CONCRETE);
        for (int y : new int[]{1, 2, 3, 4}) b.sign(0, y, -1, NORTH, DyeColor.WHITE);
        b.set(0, 5, -1, States.LAMP);
    }

    private void garden(Brush b) {
        for (int side : new int[]{-1, 1}) {
            Brush g = b.at(side * (W - R), 0, 0);
            g.fill(side * 11, -1, 0, side * 8, -1, 4, Blocks.GRASS_BLOCK);
            Street.tree(g.at(side * 9, 0, 3), side < 0 ? Blocks.CHERRY_LOG : Blocks.BIRCH_LOG, side < 0 ? Blocks.CHERRY_LEAVES : Blocks.BIRCH_LEAVES, 5 + side);
            if (side < 0) {
                Street.planter(g.at(-11, 0, 8), 3, Blocks.AZALEA_LEAVES);
                Street.bench(g.at(-9, 0, 6));
            }
            for (int[] f : new int[][]{{10, 1}, {11, 3}, {8, 1}, {11, 0}, {10, 4}}) g.set(side * f[0], 0, f[1], f[1] % 2 == 0 ? Blocks.PINK_TULIP : Blocks.OXEYE_DAISY);
            Street.lamp(g.at(side * 11, 0, -3).facing(side < 0 ? EAST : WEST));
        }
        b.fill(-1, -2, 1, 1, -2, 3, Blocks.SEA_LANTERN);
        b.fill(-1, -1, 1, 1, -1, 3, Blocks.WATER);
        b.walls(-2, -1, 0, 2, -1, 4, Blocks.DARK_PRISMARINE);
    }
}
