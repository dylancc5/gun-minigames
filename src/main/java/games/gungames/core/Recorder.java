package games.gungames.core;

import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.item.IGun;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Remembers the last seconds of everyone in a match, so a kill can be shown again. */
public final class Recorder {
    /** Bits of {@link Frame#flags}. */
    public static final int VISIBLE = 1, FIRED = 2, HURT = 4, SWUNG = 8, GROUND = 16;
    private static final int KEPT = 100;

    /** One player during one tick. {@code aim} runs from 0 to 1 as the sights come up. */
    public record Frame(Vec3 at, float yaw, float pitch, float body, float aim, Pose pose, int flags, ItemStack held) {
        public boolean is(int flag) { return (flags & flag) != 0; }

        private void write(RegistryFriendlyByteBuf b, List<ItemStack> items) {
            b.writeFloat((float) at.x).writeFloat((float) at.y).writeFloat((float) at.z).writeFloat(yaw).writeFloat(pitch).writeFloat(body).writeFloat(aim);
            b.writeEnum(pose);
            b.writeByte(flags).writeByte(items.indexOf(held));
        }

        private static Frame read(RegistryFriendlyByteBuf b, List<ItemStack> items) {
            return new Frame(new Vec3(b.readFloat(), b.readFloat(), b.readFloat()), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readEnum(Pose.class),
                    b.readByte(), items.get(b.readByte()));
        }
    }

    /** The frames of one player, oldest first; the last one is the moment of the kill. */
    public record Track(UUID player, String name, List<ItemStack> armor, List<Frame> frames) {
        void write(RegistryFriendlyByteBuf b) {
            b.writeUUID(player);
            b.writeUtf(name);
            ItemStack.OPTIONAL_LIST_STREAM_CODEC.encode(b, armor);
            List<ItemStack> items = new ArrayList<>();
            for (Frame f : frames) if (items.stream().noneMatch(s -> s == f.held)) items.add(f.held);
            ItemStack.OPTIONAL_LIST_STREAM_CODEC.encode(b, items);
            b.writeCollection(frames, (buf, f) -> f.write((RegistryFriendlyByteBuf) buf, items));
        }

        static Track read(RegistryFriendlyByteBuf b) {
            UUID player = b.readUUID();
            String name = b.readUtf();
            List<ItemStack> armor = ItemStack.OPTIONAL_LIST_STREAM_CODEC.decode(b), items = ItemStack.OPTIONAL_LIST_STREAM_CODEC.decode(b);
            return new Track(player, name, armor, b.readList(buf -> Frame.read((RegistryFriendlyByteBuf) buf, items)));
        }

        Track last(int n) { return new Track(player, name, armor, List.copyOf(frames.subList(Math.max(0, frames.size() - n), frames.size()))); }

        /** Ticks since this player last came back into play. */
        int sinceSpawn() {
            int n = frames.size();
            while (n > 0 && !frames.get(n - 1).is(VISIBLE)) n--;
            while (n > 0 && frames.get(n - 1).is(VISIBLE)) n--;
            return frames.size() - n;
        }

        /** Someone killed from beyond the grave is watched from where the killer last stood. */
        Track staying() {
            List<Frame> out = new ArrayList<>();
            for (Frame f : frames) {
                Frame before = out.isEmpty() ? null : out.getLast();
                out.add(f.is(VISIBLE) || before == null ? f : new Frame(before.at, before.yaw, before.pitch, before.body, 0, before.pose, 0, before.held));
            }
            return new Track(player, name, armor, out);
        }
    }

    /** The end of everyone's tracks, starting no earlier than the killer's last spawn. */
    static Net.Replay replay(List<Track> all, UUID killer, UUID victim, int ticks) {
        List<UUID> ids = all.stream().map(Track::player).toList();
        int k = ids.indexOf(killer), length = Math.min(ticks, all.get(k).sinceSpawn());
        return new Net.Replay(k, ids.indexOf(victim), all.stream().map(t -> t.last(length)).map(t -> t.player.equals(killer) ? t.staying() : t).toList());
    }

    private static final class Reel {
        final ArrayDeque<Frame> frames = new ArrayDeque<>();
        ItemStack held = ItemStack.EMPTY;
        int marks;
    }

    private final Map<UUID, Reel> reels = new HashMap<>();

    private Reel reel(ServerPlayer p) { return reels.computeIfAbsent(p.getUUID(), id -> new Reel()); }

    void mark(ServerPlayer p, int flag) { reel(p).marks |= flag; }
    void forget(ServerPlayer p) { reels.remove(p.getUUID()); }

    void record(ServerPlayer p, boolean visible) {
        Reel r = reel(p);
        r.frames.add(frame(p, r, visible));
        r.marks = 0;
        if (r.frames.size() > KEPT) r.frames.poll();
    }

    /** Everyone's recent past plus this very moment, which is before the victim has been moved or reset. */
    List<Track> capture(Collection<ServerPlayer> players, Match m) {
        List<Track> out = new ArrayList<>();
        for (ServerPlayer p : players) {
            Reel r = reel(p);
            List<Frame> frames = new ArrayList<>(r.frames);
            frames.add(frame(p, r, m.isFighting(p)));
            List<ItemStack> armor = new ArrayList<>();
            for (EquipmentSlot s : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) armor.add(p.getItemBySlot(s).copy());
            out.add(new Track(p.getUUID(), p.getScoreboardName(), armor, frames));
        }
        return out;
    }

    private static Frame frame(ServerPlayer p, Reel r, boolean visible) {
        if (!sameThing(r.held, p.getMainHandItem())) r.held = p.getMainHandItem().copy();
        int flags = r.marks | (visible ? VISIBLE : 0) | (p.onGround() ? GROUND : 0) | (p.swinging && p.swingTime <= 0 ? SWUNG : 0);
        return new Frame(p.position(), p.getYRot(), p.getXRot(), p.yBodyRot, IGunOperator.fromLivingEntity(p).getSynAimingProgress(), p.getPose(), flags, r.held);
    }

    /** Ammo changes with every shot, which doesn't make it a different gun. */
    private static boolean sameThing(ItemStack a, ItemStack b) {
        IGun gun = IGun.getIGunOrNull(a);
        return a.getItem() == b.getItem() && (gun == null || gun.getGunId(a).equals(gun.getGunId(b)));
    }
}
