package games.gungames.client;

import games.gungames.core.Net;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** Holds the camera on whoever the server says. Checked every tick, because the followed player can unload and load again. */
public final class FollowCamera {
    private static Net.Camera view = Net.Camera.OFF;
    /** What to go back to; null while the player has their own camera. */
    private static @Nullable CameraType before;
    private static boolean shiftWasDown;

    public static Net.Camera current() { return view; }
    static boolean isFollowing() { return view.target() >= 0 || Replay.isPlaying(); }

    public static void set(Net.Camera next) {
        Minecraft mc = Minecraft.getInstance();
        view = next;
        if (next.view() != Net.View.KILL_CAM) Replay.stop();
        if (isFollowing() && before == null) {
            before = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (!isFollowing() && before != null) {
            mc.options.setCameraType(before);
            before = null;
            if (mc.player != null) mc.setCameraEntity(mc.player);
        }
        hold(mc);
    }

    static void clear() { set(Net.Camera.OFF); }

    private static void hold(Minecraft mc) {
        if (!isFollowing() || mc.level == null) return;
        Entity target = Replay.isPlaying() ? Replay.camera() : mc.level.getEntity(view.target());
        if (target != null && mc.getCameraEntity() != target) mc.setCameraEntity(target);
    }

    /** Runs before the game reads its keys, so a click meant for the camera does nothing else. */
    static void beforeKeys(Minecraft mc) {
        boolean shift = mc.options.keyShift.isDown();
        boolean shiftPressed = shift && !shiftWasDown;
        shiftWasDown = shift;
        boolean skip = clicked(Keys.SKIP);
        if (view.view() == Net.View.OFF || mc.player == null) return;
        if (view.view() == Net.View.KILL_CAM) {
            if (skip) send(Net.CameraKey.SKIP);
            return;
        }
        if (clicked(mc.options.keyAttack)) send(Net.CameraKey.NEXT);
        if (clicked(mc.options.keyUse)) send(Net.CameraKey.PREVIOUS);
        if (shiftPressed && view.view() == Net.View.SPECTATE) send(Net.CameraKey.FREE);
    }

    static void tick(Minecraft mc) { hold(mc); }

    private static boolean clicked(KeyMapping key) {
        boolean any = false;
        while (key.consumeClick()) any = true;
        return any;
    }

    private static void send(Net.CameraKey key) { PacketDistributor.sendToServer(new Net.CameraInput(key)); }
}
