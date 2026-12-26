package games.gungames.client;

import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.client.gameplay.LocalPlayerSprint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;

/**
 * Remembers that you were running until you let go of forward. TaCZ stops the sprint for every shot, aim and reload,
 * and the game only starts it again while the sprint key is held.
 */
final class SprintKeeper {
    /** Sprinting delays the next shot, so it waits this long after the gun was last busy. */
    private static final int AFTER_GUN = 6;
    private static final float RUNNING = 0.8f;

    private static boolean wanted;
    private static int wait;

    static boolean isWanted() { return wanted; }

    static void clear() {
        wanted = false;
        wait = 0;
    }

    static void update(LocalPlayer p, Input input) {
        if (Minecraft.getInstance().screen != null) return;
        if (!input.up) wanted = false;
        else if (p.isSprinting()) wanted = true;
        if (!gunAllows(p)) {
            wait = AFTER_GUN;
            return;
        }
        if (wait > 0) wait--;
        else if (wanted && !p.isSprinting() && !input.shiftKeyDown && input.forwardImpulse >= RUNNING && !p.isUsingItem() && !p.isFallFlying()) p.setSprinting(true);
    }

    private static boolean gunAllows(LocalPlayer p) {
        return new LocalPlayerSprint(IClientPlayerGunOperator.fromLocalPlayer(p).getDataHolder(), p).getProcessedSprintStatus(true);
    }
}
