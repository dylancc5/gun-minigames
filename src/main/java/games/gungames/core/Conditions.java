package games.gungames.core;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.network.PacketDistributor;

public enum Conditions {
    DAY("Clear day"), NIGHT("Night"), RAIN("Rain"), FOG("Fog");

    public final String title;

    Conditions(String title) { this.title = title; }

    public static Conditions roll(RandomSource rng) {
        float r = rng.nextFloat();
        return r < 0.55f ? DAY : r < 0.72f ? NIGHT : r < 0.87f ? RAIN : FOG;
    }

    public void apply(MinecraftServer server) {
        var level = server.overworld();
        level.setDayTime(this == NIGHT ? 18000 : this == RAIN ? 9000 : 5000);
        if (this == RAIN) level.setWeatherParameters(0, 1_000_000, true, false);
        else level.setWeatherParameters(1_000_000, 0, false, false);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sync(p);
    }

    public void sync(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new FogPayload(this == FOG));
    }
}
