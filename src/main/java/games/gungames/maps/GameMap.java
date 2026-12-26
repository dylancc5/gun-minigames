package games.gungames.maps;

import games.gungames.core.Arena;
import net.minecraft.world.phys.AABB;

public interface GameMap {
    Arena arena();
    /** Everything inside the invisible walls. */
    default AABB volume() { return arena().bounds(); }
    /** Bump to rebuild the map in existing worlds. */
    int version();
    void build(Brush b);
}
