package games.gungames.maps;

import games.gungames.core.Arena;
import games.gungames.core.Mode;
import games.gungames.core.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;

/** Roof garden above the city: eight booths in a horseshoe around the arrival spot, with the range, news and high scores at its open end. */
public final class LobbyMap implements GameMap {
    private static final int Y = 64, W = 15, NORTH_EDGE = -15, SOUTH_EDGE = 19, H = 10, BOARD_Z = 18, BOARD_X = 7;
    private static final double PLAZA = 13.2;
    private static final BlockPos RANGE = new BlockPos(0, Y, 16);
    /** From the left end to the right one, in the order of the modes. */
    private static final List<BlockPos> BOOTHS = List.of(booth(-11, -2), booth(-9, -6), booth(-6, -9), booth(-2, -11), booth(2, -11), booth(6, -9), booth(9, -6), booth(11, -2));

    private record Look(Block floor, Block emblem, String name) { }

    private static final Look RANGE_LOOK = new Look(Blocks.GRAY_CONCRETE, Blocks.TARGET, "SHOOTING\nRANGE");

    private final Arena arena = new Arena("lobby", "Lobby", "", Items.COMPASS, new AABB(-W, Y - 1, NORTH_EDGE, W + 1, Y + H, SOUTH_EDGE + 1),
            List.of(new Spot(0.5, Y, 8.5, 180), new Spot(-1.5, Y, 9.5, 180), new Spot(2.5, Y, 9.5, 180), new Spot(-0.5, Y, 10.5, 180), new Spot(1.5, Y, 10.5, 180)));

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 10; }

    public static final BlockPos TODAY = new BlockPos(BOARD_X - 1, Y + 3, BOARD_Z - 1), ALL_TIME = new BlockPos(BOARD_X + 1, Y + 3, BOARD_Z - 1), NEWS = new BlockPos(-BOARD_X, Y + 3, BOARD_Z - 1);

    /** Where the Play again button goes once there is something to play again. */
    public static final BlockPos AGAIN = new BlockPos(0, Y + 1, -1);
    public static final BlockState AGAIN_BUTTON = Blocks.POLISHED_BLACKSTONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.FLOOR);
    public static final Vec3 STATUS = AGAIN.getBottomCenter().add(0, 3.4, 0), AGAIN_TEXT = AGAIN.getBottomCenter().add(0, 0.6, 0);
    /** The floating names of the booths. */
    public static final Map<Vec3, String> NAMES = names();

    private static Map<Vec3, String> names() {
        Map<Vec3, String> out = new HashMap<>();
        for (int i = 0; i < BOOTHS.size(); i++) out.put(above(BOOTHS.get(i)), look(Mode.values()[i]).name);
        out.put(above(RANGE), RANGE_LOOK.name);
        return Map.copyOf(out);
    }

    private static Vec3 above(BlockPos booth) { return booth.getBottomCenter().add(0, 3, 0); }
    private static BlockPos booth(int x, int z) { return new BlockPos(x, Y, z); }
    private static boolean isBooth(BlockPos booth, BlockPos p) { return Math.abs(p.getX() - booth.getX()) <= 1 && Math.abs(p.getZ() - booth.getZ()) <= 1 && p.getY() >= Y - 1 && p.getY() <= Y + 3; }

    public boolean isRangeDoor(BlockPos p) { return isBooth(RANGE, p); }
    public boolean isAgain(BlockPos p) { return p.equals(AGAIN); }
    /** Whether right-clicking this block does something in the lobby. */
    public boolean reacts(BlockPos p) { return isAgain(p) || isRangeDoor(p) || modeAt(p) != null; }

    /** The mode whose booth is at this position. */
    public @Nullable Mode modeAt(BlockPos pos) {
        for (int i = 0; i < BOOTHS.size(); i++) if (isBooth(BOOTHS.get(i), pos)) return Mode.values()[i];
        return null;
    }

    private static Look look(Mode m) {
        return switch (m) {
            case BATTLE_ROYALE -> new Look(Blocks.PURPLE_CONCRETE, Blocks.AMETHYST_BLOCK, "BATTLE\nROYALE");
            case TEAM_DEATHMATCH -> new Look(Blocks.RED_CONCRETE, Blocks.REDSTONE_BLOCK, "TEAM\nDEATHMATCH");
            case FREE_FOR_ALL -> new Look(Blocks.ORANGE_CONCRETE, Blocks.WAXED_COPPER_BLOCK, "FREE\nFOR ALL");
            case GUN_GAME -> new Look(Blocks.YELLOW_CONCRETE, Blocks.GOLD_BLOCK, "GUN\nGAME");
            case KING_OF_THE_HILL -> new Look(Blocks.LIGHT_BLUE_CONCRETE, Blocks.DIAMOND_BLOCK, "KING OF\nTHE HILL");
            case ONE_IN_THE_CHAMBER -> new Look(Blocks.WHITE_CONCRETE, Blocks.IRON_BLOCK, "ONE IN THE\nCHAMBER");
            case KILL_CONFIRM -> new Look(Blocks.PINK_CONCRETE, Blocks.CHERRY_PLANKS, "KILL\nCONFIRM");
            case BLACKOUT -> new Look(Blocks.BLACK_CONCRETE, Blocks.OBSIDIAN, "BLACKOUT");
            case CHALLENGE -> throw new IllegalArgumentException("1v1s have no booth");
        };
    }

    @Override public void build(Brush world) {
        Brush b = world.at(0, Y, 0);
        Building.skyline(b.at(0, 0, (NORTH_EDGE + SOUTH_EDGE) / 2), SOUTH_EDGE, 12);
        Building.solid(b.at(-W, -41, NORTH_EDGE), 2 * W + 1, SOUTH_EDGE - NORTH_EDGE + 1, 8, Building.OFFICE, Building.Front.WINDOWS, 6);
        b.clear(-W, -1, NORTH_EDGE, W, H, SOUTH_EDGE);
        roof(b);
        garden(b);
        lounge(b);
        mirror(b);
        for (int i = 0; i < BOOTHS.size(); i++) booth(world.at(BOOTHS.get(i).getX(), Y, BOOTHS.get(i).getZ()), look(Mode.values()[i]));
        booth(world.at(RANGE.getX(), Y, RANGE.getZ()), RANGE_LOOK);
        middle(b.at(0, 0, -1));
        boards(b);
        b.ambient(-W + 1, 0, NORTH_EDGE + 1, W - 1, 5, SOUTH_EDGE - 1, 11, 4);
        b.enclose(-W, 0, NORTH_EDGE, W, H, SOUTH_EDGE);
    }

    private static boolean isPaved(int x, int z) { return Math.hypot(x, z) <= PLAZA || Math.abs(x) <= 3 && z > 0 || z >= 14; }

    private void roof(Brush b) {
        b.fill(-W, -1, NORTH_EDGE, W, -1, SOUTH_EDGE, (x, y, z) -> {
            double away = Math.hypot(x, z);
            if (!isPaved(x, z)) return Blocks.GRASS_BLOCK.defaultBlockState();
            return (away > PLAZA - 1 && away <= PLAZA && !(Math.abs(x) <= 3 && z > 0) ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE).defaultBlockState();
        });
        b.walls(-W, 0, NORTH_EDGE, W, 0, SOUTH_EDGE, Blocks.SMOOTH_QUARTZ);
        b.walls(-W, 1, NORTH_EDGE, W, 1, SOUTH_EDGE, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE);
    }

    /** Hedges behind the booths, planters where two more booths could go, and a tree in each corner. West half only. */
    private void garden(Brush b) {
        for (int x = -W + 1; x <= 0; x++)
            for (int z = NORTH_EDGE + 1; z <= 5; z++) {
                double away = Math.hypot(x, z);
                if (away > PLAZA && away <= PLAZA + 2) b.fill(x, 0, z, x, 1, z, States.leaves(Noise.at(x, 0, z, 3) < 0.25 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
            }
        b.fill(-12, 0, 1, -10, 0, 3, Blocks.SPRUCE_PLANKS);
        b.fill(-12, 1, 1, -10, 1, 3, States.leaves(Blocks.FLOWERING_AZALEA_LEAVES));
        Street.tree(b.at(-11, 0, 10), Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, 5);
        Street.tree(b.at(-13, 0, -13), Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, 4);
        for (int[] f : new int[][]{{-8, 12}, {-13, 8}, {-9, 11}, {-13, 12}}) b.set(f[0], 0, f[1], f[1] % 2 == 0 ? Blocks.PINK_TULIP : Blocks.OXEYE_DAISY);
    }

    private void lounge(Brush b) {
        b.fill(-13, 0, 17, -11, 0, 17, States.stair(Blocks.WARPED_STAIRS, SOUTH));
        b.set(-4, 0, 14, Blocks.POLISHED_BLACKSTONE_WALL);
        b.set(-4, 1, 14, States.LANTERN);
    }

    private void mirror(Brush b) {
        for (int x = 1; x <= W; x++)
            for (int z = NORTH_EDGE; z <= SOUTH_EDGE; z++)
                for (int y = -1; y < H; y++) b.set(x, y, z, b.get(-x, y, z).mirror(Mirror.FRONT_BACK));
    }

    /** The same from every side, so it can stand anywhere on the curve. */
    private void booth(Brush b, Look look) {
        b.fill(-1, -1, -1, 1, -1, 1, look.floor);
        b.set(0, 0, 0, Blocks.POLISHED_DEEPSLATE);
        b.set(0, 1, 0, look.emblem);
        b.set(0, 2, 0, Blocks.DARK_OAK_SLAB);
        b.set(0, 4, 0, States.light(12));
    }

    /** Low enough to see the booths behind it. */
    private void middle(Brush b) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (Math.hypot(x, z) < 2.5) b.set(x, -1, z, Blocks.POLISHED_DEEPSLATE);
        b.set(0, 0, 0, Blocks.POLISHED_DEEPSLATE);
    }

    private void boards(Brush b) {
        for (int side : new int[]{-1, 1}) {
            b.fill(side * BOARD_X - 2, 0, BOARD_Z, side * BOARD_X + 2, 4, BOARD_Z, Blocks.POLISHED_DEEPSLATE);
            b.fill(side * BOARD_X - 2, 4, BOARD_Z - 1, side * BOARD_X + 2, 4, BOARD_Z - 1, Blocks.DARK_OAK_SLAB);
        }
        b.sign(-BOARD_X, 3, BOARD_Z - 1, NORTH, DyeColor.WHITE);
        for (int x = -1; x <= 1; x++) b.sign(-BOARD_X + x, 2, BOARD_Z - 1, NORTH, DyeColor.WHITE);
        for (int x : new int[]{-1, 1}) for (int y = 1; y <= 3; y++) b.sign(BOARD_X + x, y, BOARD_Z - 1, NORTH, DyeColor.YELLOW);
    }
}
