package games.gungames.client;

import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.api.entity.IGunOperator;
import net.minecraft.client.player.LocalPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * While a gun is put away TaCZ stops your aim on this side only. If you let go of the button then, the server is never told, and
 * goes on slowing you, blocking your sprint and lowering your mouse sensitivity.
 */
final class AimSync {
    static void tick(@Nullable LocalPlayer p) {
        if (p == null || p.isSpectator()) return;
        IClientPlayerGunOperator mine = IClientPlayerGunOperator.fromLocalPlayer(p);
        if (!mine.isAim() && IGunOperator.fromLivingEntity(p).getSynIsAiming()) mine.aim(false);
    }
}
