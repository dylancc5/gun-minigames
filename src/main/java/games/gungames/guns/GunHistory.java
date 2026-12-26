package games.gungames.guns;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/** Remembers which match each gun last appeared in, so recent guns come up less. */
public final class GunHistory extends SavedData {
    private static final double RECOVERY_MATCHES = 3, FLOOR = 0.08;

    private final Map<String, Integer> lastSeen = new HashMap<>();
    private int match;

    public static GunHistory of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(GunHistory::new, GunHistory::read), "gungames_history");
    }

    private static GunHistory read(CompoundTag tag, HolderLookup.Provider p) {
        GunHistory h = new GunHistory();
        h.match = tag.getInt("match");
        CompoundTag seen = tag.getCompound("seen");
        for (String k : seen.getAllKeys()) h.lastSeen.put(k, seen.getInt(k));
        return h;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider p) {
        CompoundTag seen = new CompoundTag();
        lastSeen.forEach(seen::putInt);
        tag.put("seen", seen);
        tag.putInt("match", match);
        return tag;
    }

    public void nextMatch() {
        match++;
        setDirty();
    }

    public void used(Gun g) {
        lastSeen.put(g.id().toString(), match);
        setDirty();
    }

    public double weight(Gun g) {
        Integer seen = lastSeen.get(g.id().toString());
        return seen == null ? 1 : Math.max(FLOOR, 1 - Math.exp(-(match - seen) / RECOVERY_MATCHES));
    }
}
