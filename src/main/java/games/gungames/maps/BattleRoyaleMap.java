package games.gungames.maps;

import net.minecraft.core.BlockPos;

import java.util.List;

public interface BattleRoyaleMap extends GameMap {
    /** @param pos air block where a loot chest can stand; @param risk 1 (safe, poor) to 3 (exposed or central, rich); @param camp filled in every match, and guarded */
    record LootSpot(BlockPos pos, int risk, boolean camp) { }

    /** Many more spots than one match uses, so each match picks a different subset. */
    List<LootSpot> lootSpots();
}
