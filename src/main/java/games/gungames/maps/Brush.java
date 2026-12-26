package games.gungames.maps;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Block placement in local coordinates. {@link #at} and {@link #turn} give a moved or rotated brush on the same canvas. */
public final class Brush {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private final Canvas canvas;
    private final BlockPos origin;
    private final Rotation rotation;

    public Brush() { this(new Canvas(), BlockPos.ZERO, Rotation.NONE); }

    private Brush(Canvas canvas, BlockPos origin, Rotation rotation) {
        this.canvas = canvas;
        this.origin = origin;
        this.rotation = rotation;
    }

    public Brush at(int x, int y, int z) { return new Brush(canvas, world(x, y, z), rotation); }
    public Brush turn(Rotation r) { return new Brush(canvas, origin, rotation.getRotated(r)); }

    /** Turned so that local north (negative z) points to {@code d}. */
    public Brush facing(Direction d) {
        return turn(switch (d) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        });
    }

    public BlockPos world(int x, int y, int z) { return origin.offset(new BlockPos(x, y, z).rotate(rotation)); }

    public BlockState get(int x, int y, int z) {
        BlockPos p = world(x, y, z);
        return canvas.get(p.getX(), p.getY(), p.getZ());
    }

    public boolean isAir(int x, int y, int z) { return get(x, y, z).isAir(); }
    public boolean isFloor(int x, int y, int z) { return get(x, y, z).blocksMotion(); }

    public void set(int x, int y, int z, BlockState s) {
        BlockPos p = world(x, y, z);
        canvas.set(p.getX(), p.getY(), p.getZ(), s.rotate(rotation));
    }

    public void set(int x, int y, int z, Block b) { set(x, y, z, b.defaultBlockState()); }
    public void set(int x, int y, int z, Paint p) { set(x, y, z, p.at(x, y, z)); }
    public void put(int x, int y, int z, BlockState s) { if (isAir(x, y, z)) set(x, y, z, s); }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, Paint p) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, p);
    }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) { fill(x1, y1, z1, x2, y2, z2, (x, y, z) -> s); }
    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block b) { fill(x1, y1, z1, x2, y2, z2, b.defaultBlockState()); }
    public void clear(int x1, int y1, int z1, int x2, int y2, int z2) { fill(x1, y1, z1, x2, y2, z2, AIR); }

    /** The four sides of a box, no floor or roof. */
    public void walls(int x1, int y1, int z1, int x2, int y2, int z2, Paint p) {
        fill(x1, y1, z1, x2, y2, z1, p);
        fill(x1, y1, z2, x2, y2, z2, p);
        fill(x1, y1, z1, x1, y2, z2, p);
        fill(x2, y1, z1, x2, y2, z2, p);
    }

    public void walls(int x1, int y1, int z1, int x2, int y2, int z2, Block b) { walls(x1, y1, z1, x2, y2, z2, Paint.of(b)); }

    /** A wall sign whose text faces {@code front}. */
    public void sign(int x, int y, int z, Direction front, DyeColor color, String... lines) {
        set(x, y, z, Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, front));
        canvas.sign(world(x, y, z), color, List.of(lines));
    }

    public void loot(int x, int y, int z, int risk) { canvas.loot.add(new BattleRoyaleMap.LootSpot(world(x, y, z), risk, false)); }
    public void campLoot(int x, int y, int z) { canvas.loot.add(new BattleRoyaleMap.LootSpot(world(x, y, z), 3, true)); }
    List<BattleRoyaleMap.LootSpot> loot() { return List.copyOf(canvas.loot); }

    /** Hidden light every {@code step} blocks over every floor in the box, for places the visible lamps do not reach. */
    public void ambient(int x1, int y1, int z1, int x2, int y2, int z2, int level, int step) {
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                if (Math.floorMod(x + (Math.floorDiv(z, step) & 1) * step / 2, step) != 0 || Math.floorMod(z, step) != 0) continue;
                for (int y = y1; y < y2; y++) {
                    if (isFloor(x, y - 1, z) && isAir(x, y, z) && isAir(x, y + 1, z)) set(x, y + 1, z, States.light(level));
                }
            }
    }

    /** Invisible walls on the box's sides and top, filling every gap the map left open there. */
    public void enclose(int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                seal(x, y, z1, 0, -1);
                seal(x, y, z2, 0, 1);
            }
            for (int z = z1; z <= z2; z++) {
                seal(x1, y, z, -1, 0);
                seal(x2, y, z, 1, 0);
            }
        }
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) put(x, y2, z, Boundary.state());
    }

    private void seal(int x, int y, int z, int outX, int outZ) {
        BlockState s = get(x, y, z);
        if (s.isAir() || s.liquid()) set(x, y, z, Boundary.replacing(s));
        else if (!s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) put(x + outX, y, z + outZ, Boundary.state());
    }

    /** Makes the box half-turn symmetric about the origin by copying the half with negative z. */
    public void mirrorHalfTurn(int reach, int y1, int y2) {
        for (int y = y1; y <= y2; y++)
            for (int z = 0; z <= reach; z++)
                for (int x = -reach; x <= reach; x++) {
                    if (z > 0 || x > 0) set(x, y, z, get(-x, y, -z).rotate(Rotation.CLOCKWISE_180));
                }
    }

    void flush(ServerLevel level) { canvas.flush(level); }
}
