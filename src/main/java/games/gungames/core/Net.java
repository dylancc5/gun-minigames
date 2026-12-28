package games.gungames.core;

import games.gungames.GunGames;
import games.gungames.client.Darkness;
import games.gungames.client.FollowCamera;
import games.gungames.client.Hud;
import games.gungames.client.Minimap;
import games.gungames.client.ShotHints;
import games.gungames.client.SlideInput;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.HandlerThread;

import java.util.List;
import java.util.Optional;

/** Every message between server and client. Bump VERSION on any change, so mismatched copies are refused at join. */
public final class Net {
    private static final String VERSION = "9";

    public record Banner(Component title, Component subtitle, int stay) implements CustomPacketPayload {
        static final Type<Banner> TYPE = named("banner");
        static final StreamCodec<RegistryFriendlyByteBuf, Banner> CODEC = StreamCodec.composite(ComponentSerialization.TRUSTED_STREAM_CODEC, Banner::title,
                ComponentSerialization.TRUSTED_STREAM_CODEC, Banner::subtitle, ByteBufCodecs.VAR_INT, Banner::stay, Banner::new);
        @Override public Type<Banner> type() { return TYPE; }
    }

    /** Whether everything without a light of its own is pitch black. */
    public record Dark(boolean on) implements CustomPacketPayload {
        static final Type<Dark> TYPE = named("dark");
        static final StreamCodec<RegistryFriendlyByteBuf, Dark> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Dark::on, Dark::new);
        @Override public Type<Dark> type() { return TYPE; }
    }

    public enum View { OFF, KILL_CAM, SPECTATE, FREE }

    /** @param target entity id to look at in the KILL_CAM and SPECTATE views */
    public record Camera(View view, int target, Component title, Component detail) implements CustomPacketPayload {
        public static final Camera OFF = new Camera(View.OFF, -1, Component.empty(), Component.empty());
        static final Type<Camera> TYPE = named("camera");
        static final StreamCodec<RegistryFriendlyByteBuf, Camera> CODEC = StreamCodec.composite(ByteBufCodecs.idMapper(i -> View.values()[i], View::ordinal), Camera::view,
                ByteBufCodecs.VAR_INT, Camera::target, ComponentSerialization.TRUSTED_STREAM_CODEC, Camera::title,
                ComponentSerialization.TRUSTED_STREAM_CODEC, Camera::detail, Camera::new);
        @Override public Type<Camera> type() { return TYPE; }
    }

    /** Sent on join, so sliding only works in worlds this mod runs. */
    public record SlideRules(float speed, int ticks, int cooldown) implements CustomPacketPayload {
        static final Type<SlideRules> TYPE = named("slide_rules");
        static final StreamCodec<RegistryFriendlyByteBuf, SlideRules> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, SlideRules::speed,
                ByteBufCodecs.VAR_INT, SlideRules::ticks, ByteBufCodecs.VAR_INT, SlideRules::cooldown, SlideRules::new);
        @Override public Type<SlideRules> type() { return TYPE; }
    }

    public record Slide(boolean on) implements CustomPacketPayload {
        static final Type<Slide> TYPE = named("slide");
        static final StreamCodec<RegistryFriendlyByteBuf, Slide> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Slide::on, Slide::new);
        @Override public Type<Slide> type() { return TYPE; }
    }

    /** A kill to show again. @param killer index into tracks, like victim */
    public record Replay(int killer, int victim, List<Recorder.Track> tracks) implements CustomPacketPayload {
        static final Type<Replay> TYPE = named("replay");
        static final StreamCodec<RegistryFriendlyByteBuf, Replay> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Replay::killer, ByteBufCodecs.VAR_INT, Replay::victim,
                StreamCodec.of((b, tracks) -> b.writeCollection(tracks, (buf, t) -> t.write((RegistryFriendlyByteBuf) buf)),
                        b -> b.readList(buf -> Recorder.Track.read((RegistryFriendlyByteBuf) buf))), Replay::tracks, Replay::new);
        @Override public Type<Replay> type() { return TYPE; }
    }

    /** @param colors rows of packed map colors, {@code width} long */
    public record MapPicture(int minX, int minZ, int width, byte[] colors) implements CustomPacketPayload {
        static final Type<MapPicture> TYPE = named("map_picture");
        static final StreamCodec<RegistryFriendlyByteBuf, MapPicture> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, MapPicture::minX, ByteBufCodecs.VAR_INT, MapPicture::minZ,
                ByteBufCodecs.VAR_INT, MapPicture::width, ByteBufCodecs.BYTE_ARRAY, MapPicture::colors, MapPicture::new);
        @Override public Type<MapPicture> type() { return TYPE; }
    }

    public record Blips(Radar.Marks marks, List<Radar.Blip> players) implements CustomPacketPayload {
        static final Type<Blips> TYPE = named("blips");
        private static final StreamCodec<RegistryFriendlyByteBuf, List<Radar.Blip>> LIST = StreamCodec.<RegistryFriendlyByteBuf, Radar.Blip, Radar.Kind, Float, Float>composite(
                ByteBufCodecs.idMapper(i -> Radar.Kind.values()[i], Radar.Kind::ordinal).cast(), Radar.Blip::kind, ByteBufCodecs.FLOAT.cast(), Radar.Blip::x, ByteBufCodecs.FLOAT.cast(), Radar.Blip::z,
                Radar.Blip::new).apply(ByteBufCodecs.list());
        private static final StreamCodec<RegistryFriendlyByteBuf, Optional<Radar.Ring>> RING = ByteBufCodecs.optional(StreamCodec.composite(
                ByteBufCodecs.FLOAT, Radar.Ring::x, ByteBufCodecs.FLOAT, Radar.Ring::z, ByteBufCodecs.FLOAT, Radar.Ring::radius, Radar.Ring::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Blips> CODEC = StreamCodec.composite(RING, b -> Optional.ofNullable(b.marks.storm()), RING, b -> Optional.ofNullable(b.marks.next()),
                LIST, b -> b.marks.blips(), LIST, Blips::players, (storm, next, marks, players) -> new Blips(new Radar.Marks(storm.orElse(null), next.orElse(null), marks), players));
        @Override public Type<Blips> type() { return TYPE; }
    }

    /** Where a shot came from. A miss only carries a rounded direction, as a point far off that way. @param ticks how long it shows; 0 takes every hint away */
    public record ShotHint(int shooter, float x, float z, float strength, int ticks, boolean hit) implements CustomPacketPayload {
        static final ShotHint CLEAR = new ShotHint(0, 0, 0, 0, 0, false);
        static final Type<ShotHint> TYPE = named("shot_hint");
        static final StreamCodec<RegistryFriendlyByteBuf, ShotHint> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, ShotHint::shooter, ByteBufCodecs.FLOAT, ShotHint::x,
                ByteBufCodecs.FLOAT, ShotHint::z, ByteBufCodecs.FLOAT, ShotHint::strength, ByteBufCodecs.VAR_INT, ShotHint::ticks, ByteBufCodecs.BOOL, ShotHint::hit, ShotHint::new);
        @Override public Type<ShotHint> type() { return TYPE; }
    }

    /** @param sentAt the host's clock, sent back unchanged in the answer */
    public record Ping(long sentAt) implements CustomPacketPayload {
        static final Type<Ping> TYPE = named("ping");
        static final StreamCodec<RegistryFriendlyByteBuf, Ping> CODEC = ByteBufCodecs.VAR_LONG.map(Ping::new, Ping::sentAt).cast();
        @Override public Type<Ping> type() { return TYPE; }
    }

    public record Pong(long sentAt) implements CustomPacketPayload {
        static final Type<Pong> TYPE = named("pong");
        static final StreamCodec<RegistryFriendlyByteBuf, Pong> CODEC = ByteBufCodecs.VAR_LONG.map(Pong::new, Pong::sentAt).cast();
        @Override public Type<Pong> type() { return TYPE; }
    }

    public enum CameraKey { SKIP, NEXT, PREVIOUS, FREE }

    public record CameraInput(CameraKey key) implements CustomPacketPayload {
        static final Type<CameraInput> TYPE = named("camera_input");
        static final StreamCodec<RegistryFriendlyByteBuf, CameraInput> CODEC = ByteBufCodecs.idMapper(i -> CameraKey.values()[i], CameraKey::ordinal)
                .map(CameraInput::new, CameraInput::key).cast();
        @Override public Type<CameraInput> type() { return TYPE; }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(GunGames.ID, name));
    }

    public static void register(RegisterPayloadHandlersEvent e) {
        e.registrar(VERSION)
                .playToClient(FogPayload.TYPE, FogPayload.CODEC, (p, ctx) -> FogPayload.active = p.on())
                .playToClient(Banner.TYPE, Banner.CODEC, (p, ctx) -> Hud.show(p))
                .playToClient(Dark.TYPE, Dark.CODEC, (p, ctx) -> Darkness.set(p.on()))
                .playToClient(Camera.TYPE, Camera.CODEC, (p, ctx) -> FollowCamera.set(p))
                .playToClient(Replay.TYPE, Replay.CODEC, (p, ctx) -> games.gungames.client.Replay.start(p))
                .playToClient(MapPicture.TYPE, MapPicture.CODEC, (p, ctx) -> Minimap.receive(p))
                .playToClient(Blips.TYPE, Blips.CODEC, (p, ctx) -> Minimap.receive(p))
                .playToClient(ShotHint.TYPE, ShotHint.CODEC, (p, ctx) -> ShotHints.receive(p))
                .playToClient(SlideRules.TYPE, SlideRules.CODEC, (p, ctx) -> SlideInput.allow(p))
                .playToServer(Slide.TYPE, Slide.CODEC, (p, ctx) -> { if (Hub.get() != null) Hub.get().slide.set((ServerPlayer) ctx.player(), p.on()); })
                .playToServer(CameraInput.TYPE, CameraInput.CODEC, (p, ctx) -> { if (Hub.get() != null) Hub.get().follow.input((ServerPlayer) ctx.player(), p.key()); })
                .executesOn(HandlerThread.NETWORK)
                .playToClient(Ping.TYPE, Ping.CODEC, (p, ctx) -> ctx.reply(new Pong(p.sentAt())))
                .playToServer(Pong.TYPE, Pong.CODEC, (p, ctx) -> { if (Hub.get() != null) Hub.get().pings.answered(ctx.player().getUUID(), p.sentAt()); });
    }
}
