package games.gungames.maps;

import games.gungames.core.Arena;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import static games.gungames.maps.Arenas.spot;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;

/** A freight yard: a tunnel of containers across the middle under a gantry crane. Only the northern half is drawn. */
final class DuelYard implements GameMap {
    private static final int X = 2100, R = 15, H = 18;

    private final Arena arena = Arenas.square("duel_yard", "Freight Yard", "Container duel", Items.CHAIN, X, R, H, spot(0, -13, 0), spot(0, 13, 180));

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 1; }

    @Override public void build(Brush world) {
        Brush b = world.at(X, Arenas.Y, 0);
        Building.surround(b, R, 17);
        half(b);
        b.mirrorHalfTurn(R + 9, -2, H + 6);
        b.enclose(-R, 0, -R, R, H, R);
    }

    private static Paint ribs(Block main, Block rib) { return (x, y, z) -> (Math.floorMod(x, 2) == 0 ? main : rib).defaultBlockState(); }

    private void half(Brush b) {
        b.fill(-R, -2, -R, R, -2, 0, Blocks.STONE);
        b.fill(-R, -1, -R, R, -1, 0, Street.ASPHALT);
        for (int x : new int[]{-8, 8}) b.fill(x, -1, -14, x, -1, 0, Blocks.YELLOW_TERRACOTTA);
        b.fill(-8, -1, -9, 8, -1, -9, Blocks.YELLOW_TERRACOTTA);

        b.fill(-6, 0, -2, 6, 3, -2, ribs(Blocks.BLUE_CONCRETE, Blocks.BLUE_TERRACOTTA));
        b.fill(-6, 3, -2, 6, 3, 0, ribs(Blocks.BLUE_CONCRETE, Blocks.BLUE_TERRACOTTA));
        b.fill(-6, 3, -2, 6, 3, -2, Blocks.CYAN_TERRACOTTA);
        for (int x : new int[]{-6, 6}) b.fill(x, 0, -2, x, 3, -2, Blocks.CYAN_TERRACOTTA);
        b.fill(-6, -1, -2, 6, -1, 0, Blocks.SPRUCE_PLANKS);
        b.clear(2, 0, -2, 3, 2, -2);
        b.set(-3, 0, -1, Blocks.SPRUCE_PLANKS);
        b.set(-3, 1, -1, Blocks.SPRUCE_SLAB);
        b.set(-4, 2, 0, States.HANGING_LANTERN);
        b.set(0, 2, 0, States.light(12));
        Paint upper = (x, y, z) -> (Math.floorMod(z, 2) == 0 ? Blocks.ORANGE_CONCRETE : Blocks.ORANGE_TERRACOTTA).defaultBlockState();
        b.fill(-1, 4, -2, 1, 6, 0, upper);
        for (int x : new int[]{-1, 1}) b.fill(x, 4, -2, x, 6, -2, Blocks.ORANGE_TERRACOTTA);
        b.fill(-1, 6, -2, 1, 6, -2, Blocks.ORANGE_TERRACOTTA);
        b.fill(3, 4, -2, 6, 4, -2, Blocks.IRON_BARS);

        Street.container(b.at(-12, 0, -13), Blocks.RED_CONCRETE, Blocks.RED_TERRACOTTA, 9, true);
        Street.container(b.at(12, 0, -12).facing(EAST), Blocks.GREEN_CONCRETE, Blocks.GREEN_TERRACOTTA, 7, false);
        Street.jersey(b.at(-3, 0, -9), 5);
        Street.crates(b.at(8, 0, -6));
        Street.pallet(b.at(-6, 0, -6), Blocks.WHITE_WOOL);
        Street.pallet(b.at(2, 0, -6), Blocks.STRIPPED_OAK_WOOD);
        climb(b.at(-8, 0, -3));
        forklift(b.at(12, 0, -4));
        crane(b);
        Street.lamp(b.at(-7, 0, -14).facing(SOUTH));
        Street.lamp(b.at(13, 0, -7).facing(SOUTH));
        Street.sandbags(b.at(-14, 0, -2), 3);
        b.sign(-2, 1, -3, NORTH, DyeColor.WHITE, "", "HARBOR FREIGHT", "BAY 7");
        b.ambient(-R + 1, 0, -R + 1, R - 1, 9, 0, 11, 3);
    }

    /** Crate steps onto the tunnel roof. */
    private void climb(Brush b) {
        b.set(-1, 0, -1, Blocks.SPRUCE_PLANKS);
        b.fill(-1, 0, 0, -1, 1, 0, Blocks.STRIPPED_SPRUCE_WOOD);
        b.fill(0, 0, 0, 0, 2, 0, Blocks.SPRUCE_PLANKS);
        b.fill(1, 0, 0, 1, 2, 0, Blocks.STRIPPED_OAK_WOOD);
    }

    private void forklift(Brush b) {
        b.fill(0, 0, 0, 1, 0, 2, Blocks.YELLOW_CONCRETE);
        b.set(0, 0, 2, Blocks.COAL_BLOCK);
        b.set(1, 0, 2, Blocks.COAL_BLOCK);
        b.fill(0, 1, 2, 1, 1, 2, Blocks.YELLOW_CONCRETE);
        b.fill(0, 1, 0, 1, 2, 0, Blocks.IRON_BARS);
        b.fill(0, 0, -1, 1, 0, -1, Blocks.POLISHED_BLACKSTONE_SLAB);
        b.fill(0, 2, 1, 1, 2, 2, Blocks.YELLOW_TERRACOTTA);
    }

    private void crane(Brush b) {
        Paint steel = Paint.of(Blocks.YELLOW_CONCRETE).speck(Blocks.YELLOW_TERRACOTTA, 0.2);
        for (int x : new int[]{-14, 14}) b.fill(x, 0, -9, x, 11, -9, steel);
        for (int x : new int[]{-14, 14}) b.fill(x, 11, -9, x, 11, 0, steel);
        b.fill(-14, 12, -1, 14, 12, 0, steel);
        for (int x = -12; x <= 12; x += 4) b.set(x, 11, -1, States.HANGING_LANTERN);
        for (int x : new int[]{-1, 1}) b.fill(x, 7, 0, x, 11, 0, Blocks.CHAIN);
    }
}
