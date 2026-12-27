package games.gungames.client;

import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Vanilla glides other players to wherever they were teleported. A move too far for legs, slides or falling happens at once instead. */
final class FarMoves {
    private static final double FAR = 16;

    static void register(IEventBus bus) {
        bus.addListener((EntityTickEvent.Pre e) -> {
            if (!isPending(e.getEntity())) return;
            Entity p = e.getEntity();
            p.setPos(p.lerpTargetX(), p.lerpTargetY(), p.lerpTargetZ());
            p.setOldPosAndRot();
        });
        bus.addListener((RenderPlayerEvent.Pre e) -> { if (isPending(e.getEntity())) e.setCanceled(true); });
    }

    private static boolean isPending(Entity e) {
        return e instanceof RemotePlayer && e.distanceToSqr(e.lerpTargetX(), e.lerpTargetY(), e.lerpTargetZ()) > FAR * FAR;
    }
}
