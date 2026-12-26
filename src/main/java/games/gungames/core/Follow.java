package games.gungames.core;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/** Points a player's camera at someone else: the kill cam and spectating. Outlives a finished match, so the last kill gets a cam too. */
public final class Follow {
    private abstract static class Cam {
        final ServerPlayer viewer;
        @Nullable ServerPlayer target;
        @Nullable Net.Camera sent;

        Cam(ServerPlayer viewer, @Nullable ServerPlayer target) {
            this.viewer = viewer;
            this.target = target;
        }

        /** Returns false once this view is over. */
        abstract boolean tick();
        abstract void input(Net.CameraKey key);
        abstract Net.Camera view();
        void finished() { }
    }

    private static final class KillCam extends Cam {
        final Component card, detail;
        final Runnable then;
        int left;

        KillCam(ServerPlayer viewer, Component card, Component detail, int ticks, Runnable then) {
            super(viewer, null);
            this.card = card;
            this.detail = detail;
            this.then = then;
            left = ticks;
        }

        @Override boolean tick() { return left-- > 0; }
        @Override void input(Net.CameraKey key) { if (key == Net.CameraKey.SKIP) left = 0; }
        @Override Net.Camera view() { return new Net.Camera(Net.View.KILL_CAM, -1, card, detail); }
        @Override void finished() { then.run(); }
    }

    private static final class Spectate extends Cam {
        final Supplier<List<ServerPlayer>> alive;
        final Function<ServerPlayer, Component> detail;
        boolean free;

        Spectate(ServerPlayer viewer, @Nullable ServerPlayer first, Supplier<List<ServerPlayer>> alive, Function<ServerPlayer, Component> detail) {
            super(viewer, first);
            this.alive = alive;
            this.detail = detail;
        }

        @Override boolean tick() {
            if (!alive.get().contains(target)) step(1);
            return true;
        }

        private void step(int by) {
            List<ServerPlayer> all = alive.get();
            int at = all.indexOf(target);
            target = all.isEmpty() ? null : at < 0 ? all.getFirst() : all.get(Math.floorMod(at + by, all.size()));
        }

        @Override void input(Net.CameraKey key) {
            switch (key) {
                case FREE -> free = true;
                case NEXT, PREVIOUS -> {
                    if (!free) step(key == Net.CameraKey.NEXT ? 1 : -1);
                    free = false;
                }
                case SKIP -> { }
            }
        }

        @Override Net.Camera view() {
            if (free || target == null) return new Net.Camera(Net.View.FREE, -1, Component.empty(), Component.empty());
            return new Net.Camera(Net.View.SPECTATE, target.getId(), Component.literal(target.getScoreboardName()), detail.apply(target));
        }
    }

    private final Map<UUID, Cam> cams = new HashMap<>();

    /** Plays the recorded kill, then runs {@code then}. Ends early if the viewer skips it. */
    public void killCam(ServerPlayer viewer, Net.Replay replay, Component card, Component detail, int ticks, Runnable then) {
        PacketDistributor.sendToPlayer(viewer, replay);
        begin(new KillCam(viewer, card, detail, ticks, then));
    }

    /** Follows living players until stopped. The viewer must be a spectator. */
    public void spectate(ServerPlayer viewer, @Nullable ServerPlayer first, Supplier<List<ServerPlayer>> alive, Function<ServerPlayer, Component> detail) {
        begin(new Spectate(viewer, first, alive, detail));
    }

    private void begin(Cam c) {
        Cam old = cams.put(c.viewer.getUUID(), c);
        if (old != null) c.sent = old.sent;
        update(c);
    }

    public void stop(ServerPlayer viewer) {
        if (cams.remove(viewer.getUUID()) != null) release(viewer);
    }

    private void release(ServerPlayer viewer) {
        viewer.setCamera(viewer);
        PacketDistributor.sendToPlayer(viewer, Net.Camera.OFF);
    }

    /** The living player this one is watching, or themselves. */
    ServerPlayer watchedBy(ServerPlayer viewer) {
        Cam c = cams.get(viewer.getUUID());
        return c != null && c.view().view() == Net.View.SPECTATE ? c.target : viewer;
    }

    void forget(ServerPlayer viewer) { cams.remove(viewer.getUUID()); }

    void input(ServerPlayer viewer, Net.CameraKey key) {
        Cam c = cams.get(viewer.getUUID());
        if (c != null) c.input(key);
    }

    /** Vanilla lets go of the camera while Shift is held, so a followed view never sees the key. */
    void beforeTick() {
        for (Cam c : cams.values()) if (c.viewer.getCamera() != c.viewer) c.viewer.setShiftKeyDown(false);
    }

    void tick() {
        for (Cam c : List.copyOf(cams.values())) {
            if (cams.get(c.viewer.getUUID()) != c) continue;
            if (c.tick()) {
                update(c);
                continue;
            }
            stop(c.viewer);
            c.finished();
        }
    }

    private void update(Cam c) {
        Net.Camera view = c.view();
        if (c.viewer.isSpectator()) {
            ServerPlayer at = view.view() == Net.View.SPECTATE ? c.target : c.viewer;
            if (c.viewer.getCamera() != at) c.viewer.setCamera(at);
        }
        if (view.equals(c.sent)) return;
        c.sent = view;
        PacketDistributor.sendToPlayer(c.viewer, view);
    }
}
