package games.gungames.core;

import games.gungames.GunGames;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.protocol.game.ClientboundResetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Per-player sidebar sent as packets, so two duels can each show their own score. */
public final class Sidebar {
    private record Shown(String title, List<Component> lines) { }

    private final Map<UUID, Shown> shown = new HashMap<>();

    private final Map<UUID, List<Component>> tabs = new HashMap<>();

    private static Objective objective(String title) {
        return new Objective(new Scoreboard(), GunGames.ID, ObjectiveCriteria.DUMMY, Component.literal(title),
                ObjectiveCriteria.RenderType.INTEGER, false, BlankFormat.INSTANCE);
    }

    public void show(ServerPlayer p, String title, List<Component> lines) {
        Shown next = new Shown(title, List.copyOf(lines));
        Shown old = shown.put(p.getUUID(), next);
        if (next.equals(old)) return;
        Objective o = objective(title);
        if (old == null) {
            p.connection.send(new ClientboundSetObjectivePacket(o, ClientboundSetObjectivePacket.METHOD_ADD));
            p.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, o));
        } else if (!old.title.equals(title)) {
            p.connection.send(new ClientboundSetObjectivePacket(o, ClientboundSetObjectivePacket.METHOD_CHANGE));
        }
        for (int i = 0; i < next.lines.size(); i++) {
            p.connection.send(new ClientboundSetScorePacket("line" + i, GunGames.ID, next.lines.size() - i,
                    Optional.of(next.lines.get(i)), Optional.empty()));
        }
        for (int i = next.lines.size(); old != null && i < old.lines.size(); i++) {
            p.connection.send(new ClientboundResetScorePacket("line" + i, GunGames.ID));
        }
    }

    /** Extra lines under the player list, shown while Tab is held. */
    public void tab(ServerPlayer p, List<Component> lines) {
        if (List.copyOf(lines).equals(tabs.put(p.getUUID(), List.copyOf(lines)))) return;
        p.connection.send(new ClientboundTabListPacket(Component.empty(), ComponentUtils.formatList(lines, Component.literal("\n"))));
    }

    public void hide(ServerPlayer p) {
        tab(p, List.of());
        if (shown.remove(p.getUUID()) != null) {
            p.connection.send(new ClientboundSetObjectivePacket(objective(""), ClientboundSetObjectivePacket.METHOD_REMOVE));
        }
    }

    public void forget(UUID id) {
        shown.remove(id);
        tabs.remove(id);
    }
}
