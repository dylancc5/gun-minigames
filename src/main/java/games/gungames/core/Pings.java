package games.gungames.core;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Every player's delay to the host and back, once a second. Minecraft's own number takes minutes to catch up. */
public final class Pings {
    static final int EVERY = 20;
    private static final int KEPT = 5;
    private final Map<UUID, Deque<Integer>> recent = new ConcurrentHashMap<>();

    void ask(Collection<ServerPlayer> players) { for (ServerPlayer p : players) PacketDistributor.sendToPlayer(p, new Net.Ping(System.nanoTime())); }

    /** Runs on the network thread, so waiting for the next tick doesn't count as delay. */
    void answered(UUID player, long sentAt) {
        Deque<Integer> last = recent.computeIfAbsent(player, id -> new ArrayDeque<>());
        synchronized (last) {
            last.addLast((int) ((System.nanoTime() - sentAt) / 1_000_000));
            if (last.size() > KEPT) last.removeFirst();
        }
    }

    /** The middle of the last few, in milliseconds. */
    public OptionalInt of(ServerPlayer p) {
        Deque<Integer> last = recent.get(p.getUUID());
        if (last == null) return OptionalInt.empty();
        synchronized (last) { return OptionalInt.of(last.stream().sorted().skip(last.size() / 2).findFirst().orElseThrow()); }
    }

    /** The newest one, spikes included. */
    OptionalInt latest(ServerPlayer p) {
        Deque<Integer> last = recent.get(p.getUUID());
        if (last == null) return OptionalInt.empty();
        synchronized (last) { return OptionalInt.of(last.getLast()); }
    }

    MutableComponent label(ServerPlayer p) {
        MutableComponent name = PlayerTeam.formatNameForTeam(p.getTeam(), p.getName());
        of(p).ifPresent(ms -> name.append(Component.literal("  " + ms + " ms").withStyle(ChatFormatting.GRAY)));
        return name;
    }

    void forget(ServerPlayer p) { recent.remove(p.getUUID()); }
}
