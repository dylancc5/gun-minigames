package games.gungames.maps;

import games.gungames.core.Arena;
import net.minecraft.world.phys.AABB;

public interface GameMap {
    Arena arena();
    /** Everything inside the invisible walls. */
    default AABB volume() { return arena().bounds(); }
    /** Whether the map has no lamps on purpose. */
    default boolean isDark() { return false; }
    /** Bump to rebuild the map in existing worlds. */
    int version();
    void build(Brush b);
}
