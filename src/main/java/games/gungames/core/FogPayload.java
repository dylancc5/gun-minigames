package games.gungames.core;

import games.gungames.GunGames;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record FogPayload(boolean on) implements CustomPacketPayload {
    public static volatile boolean active;
    public static final Type<FogPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(GunGames.ID, "fog"));
    public static final StreamCodec<ByteBuf, FogPayload> CODEC = ByteBufCodecs.BOOL.map(FogPayload::new, FogPayload::on);

    @Override public Type<FogPayload> type() { return TYPE; }
}
