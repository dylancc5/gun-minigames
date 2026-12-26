package games.gungames.core;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public record Spot(double x, double y, double z, float yaw) {
    public Vec3 pos() { return new Vec3(x, y, z); }

    public void send(ServerPlayer p) {
        p.stopRiding();
        p.teleportTo(p.server.overworld(), x, y, z, yaw, 0);
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
    }
}
