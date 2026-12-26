package games.gungames.maps;

import games.gungames.core.Arena;
import games.gungames.core.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** Square arenas centered on (x, z=0) with their floor at world y=64. Spots and sizes are in local coordinates. */
final class Arenas {
    static final int Y = 64;

    static Arena square(String id, String name, String blurb, Item icon, int x, int reach, int height, Spot... local) { return box(id, name, blurb, icon, x, reach, reach, height, local); }

    static Arena box(String id, String name, String blurb, Item icon, int x, int reachX, int reachZ, int height, Spot... local) {
        List<Spot> spawns = List.of(local).stream().map(s -> new Spot(x + s.x(), Y + s.y(), s.z(), s.yaw())).toList();
        return new Arena(id, name, blurb, icon, new AABB(x - reachX, Y - 1, -reachZ, x + reachX + 1, Y + height, reachZ + 1), spawns);
    }

    static BlockPos hill(int x, int z) { return new BlockPos(x, 0, z); }
    static BlockPos hill(int x, int y, int z) { return new BlockPos(x, y, z); }

    /** @param yaw 0 looks towards +z, 90 towards -x, 180 towards -z, -90 towards +x */
    static Spot spot(int x, int z, float yaw) { return new Spot(x + 0.5, 0, z + 0.5, yaw); }
    static Spot spot(int x, double y, int z, float yaw) { return new Spot(x + 0.5, y, z + 0.5, yaw); }
}
