package games.gungames.range;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Each player's best run with the gun of the day, and their best ever. */
public final class HighScores extends SavedData {
    public record Entry(UUID id, String name, int points, String gun) { }

    private LocalDate day = LocalDate.MIN;
    private final List<Entry> today = new ArrayList<>(), ever = new ArrayList<>();

    static HighScores of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(HighScores::new, HighScores::read), "gungames_scores");
    }

    private static HighScores read(CompoundTag tag, HolderLookup.Provider p) {
        HighScores s = new HighScores();
        s.day = LocalDate.ofEpochDay(tag.getLong("day"));
        s.today.addAll(read(tag.getList("today", Tag.TAG_COMPOUND)));
        s.ever.addAll(read(tag.getList("ever", Tag.TAG_COMPOUND)));
        return s;
    }

    private static List<Entry> read(ListTag list) {
        return list.stream().map(t -> (CompoundTag) t).map(t -> new Entry(t.getUUID("id"), t.getString("name"), t.getInt("points"), t.getString("gun"))).toList();
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider p) {
        tag.putLong("day", day.equals(LocalDate.MIN) ? 0 : day.toEpochDay());
        tag.put("today", write(today));
        tag.put("ever", write(ever));
        return tag;
    }

    private static ListTag write(List<Entry> entries) {
        ListTag list = new ListTag();
        for (Entry e : entries) {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", e.id);
            t.putString("name", e.name);
            t.putInt("points", e.points);
            t.putString("gun", e.gun);
            list.add(t);
        }
        return list;
    }

    /** Empties the daily board if it belongs to another day. */
    void turnTo(LocalDate now) {
        if (now.equals(day)) return;
        day = now;
        today.clear();
        setDirty();
    }

    /** @return whether this beats the player's own best of the day */
    boolean add(LocalDate ranOn, Entry e) {
        if (e.points <= 0) return false;
        keepBest(ever, e);
        setDirty();
        return ranOn.equals(day) && keepBest(today, e);
    }

    private static boolean keepBest(List<Entry> board, Entry e) {
        if (board.stream().anyMatch(o -> o.id.equals(e.id) && o.points >= e.points)) return false;
        board.removeIf(o -> o.id.equals(e.id));
        board.add(e);
        board.sort(Comparator.comparingInt(Entry::points).reversed());
        return true;
    }

    public List<Entry> today() { return List.copyOf(today); }
    public List<Entry> ever() { return List.copyOf(ever); }
}
