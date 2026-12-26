package games.gungames.client;

import com.mojang.authlib.GameProfile;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.client.particle.ThirdPersonMuzzleParticleManager;
import com.tacz.guns.client.sound.SoundPlayManager;
import com.tacz.guns.entity.sync.ModSyncedEntityData;
import games.gungames.core.Net;
import games.gungames.core.Recorder;
import games.gungames.core.Recorder.Frame;
import games.gungames.core.Recorder.Track;
import games.gungames.guns.GunRoller;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Plays a recorded kill with stand-in players, seen over the killer's shoulder. The real players are hidden meanwhile. */
public final class Replay {
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final double TELEPORT = 6, TRACER_RANGE = 80, TRACER_STEP = 0.7;
    private static final DustParticleOptions TRACER = new DustParticleOptions(new Vector3f(1, 0.85f, 0.4f), 0.4f);
    private static int nextId = Integer.MIN_VALUE / 2;

    /** A stand-in for one player. Its id and UUID are its own, because a level refuses two entities with the same one. */
    static final class Ghost extends RemotePlayer {
        final UUID player;
        boolean shown;

        Ghost(ClientLevel level, UUID player, String name) {
            super(level, new GameProfile(UUID.randomUUID(), name));
            this.player = player;
            setId(nextId++);
        }

        @Override public PlayerSkin getSkin() {
            var info = Minecraft.getInstance().getConnection().getPlayerInfo(player);
            return info == null ? super.getSkin() : info.getSkin();
        }

        /** Moved by the replay instead. */
        @Override public void tick() { }

        void place(Vec3 at, float yaw, float pitch, float body, boolean jump) {
            yHeadRotO = yHeadRot;
            yBodyRotO = yBodyRot;
            setPos(at);
            setYRot(yaw);
            setXRot(pitch);
            setYHeadRot(yaw);
            setYBodyRot(body);
            if (jump) {
                setOldPosAndRot();
                yHeadRotO = yaw;
                yBodyRotO = body;
            }
        }

        void act(Frame f) {
            shown = f.is(Recorder.VISIBLE);
            boolean jump = f.at().distanceTo(position()) > TELEPORT;
            place(f.at(), f.yaw(), f.pitch(), f.body(), jump);
            calculateEntityAnimation(false);
            setPose(f.pose());
            setOnGround(f.is(Recorder.GROUND));
            if (getMainHandItem() != f.held()) setItemSlot(EquipmentSlot.MAINHAND, f.held());
            ModSyncedEntityData.AIMING_PROGRESS_KEY.setValue(this, f.aim());
            if (hurtTime > 0) hurtTime--;
            if (f.is(Recorder.HURT)) hurtTime = hurtDuration = 10;
            updateSwingTime();
            if (f.is(Recorder.SWUNG)) swing(InteractionHand.MAIN_HAND);
            if (shown && f.is(Recorder.FIRED)) fire();
        }

        private void fire() {
            ItemStack held = getMainHandItem();
            IGun gun = IGun.getIGunOrNull(held);
            if (gun == null) return;
            shots++;
            ThirdPersonMuzzleParticleManager.onShoot(this, held);
            boolean silenced = GunRoller.attachmentsOn(held).stream().anyMatch(a -> a.contains("silencer"));
            TimelessAPI.getGunDisplay(held).ifPresent(d -> TimelessAPI.getClientGunIndex(gun.getGunId(held)).ifPresent(i -> {
                if (silenced) SoundPlayManager.playSilenceSound(this, d, i.getGunData());
                else SoundPlayManager.playShootSound(this, d, i.getGunData());
            }));
            Vec3 look = getLookAngle(), from = getEyePosition().add(0, -0.15, 0), to = level().clip(new ClipContext(from, from.add(look.scale(TRACER_RANGE)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getLocation();
            for (double d = 2; d < from.distanceTo(to); d += TRACER_STEP) {
                Vec3 at = from.add(look.scale(d));
                level().addParticle(TRACER, true, at.x, at.y, at.z, 0, 0, 0);
            }
        }

        void die() {
            shown = true;
            setHealth(0);
            deathTime = Math.min(deathTime + 1, 19);
            hurtTime = Math.max(0, hurtTime - 1);
            setOldPosAndRot();
            yHeadRotO = yHeadRot;
            yBodyRotO = yBodyRot;
        }
    }

    /** Behind, right of and slightly above the killer's head. */
    private static final double BACK = 2.4, RIGHT = 1.05, UP = 0.4, WALL_GAP = 0.2, AIM_FAR = 40, TOO_CLOSE = 1.1;
    /** As the killer's aim comes this near to the victim (cosine), the camera turns from their aim to the victim. */
    private static final double AIMED_AWAY = 0.3, AIMED_AT = 0.8;

    private static List<Track> tracks = List.of();
    private static final List<Ghost> ghosts = new ArrayList<>();
    @Nullable private static Ghost shoulder;
    private static int killer, victim, tick, length, shots;

    public static boolean isPlaying() { return shoulder != null; }
    static @Nullable Entity camera() { return shoulder; }
    static @Nullable Ghost killer() { return isPlaying() ? ghosts.get(killer) : null; }
    static @Nullable Ghost victim() { return isPlaying() ? ghosts.get(victim) : null; }
    static boolean hides(Entity e) { return isPlaying() && !(e instanceof Ghost g && g.shown && !(g == killer() && isTooClose(g))); }
    /** With a wall behind the killer the camera ends up inside their head. */
    private static boolean isTooClose(Ghost k) { return shoulder.getEyePosition().distanceTo(k.getEyePosition()) < TOO_CLOSE; }

    /** One line for the test harness: tick, length, then each stand-in's name, position, item and whether it is shown. */
    public static String describe() {
        if (!isPlaying()) return "off";
        StringBuilder out = new StringBuilder(tick + "/" + length + "/" + shots + "|" + at(shoulder) + String.format(java.util.Locale.ROOT, ",%.1f,%.1f", shoulder.getYRot(), shoulder.getXRot()) + "|" + ghosts.get(killer).getScoreboardName() + "|" + ghosts.get(victim).getScoreboardName());
        for (Ghost g : ghosts) out.append('|').append(g.getScoreboardName()).append(' ').append(at(g)).append(' ').append(g.shown).append(' ').append(g.deathTime).append(' ').append(g.getMainHandItem().getHoverName().getString().replace(' ', '_'));
        return out.toString();
    }

    private static String at(Entity e) { return String.format(java.util.Locale.ROOT, "%.1f,%.1f,%.1f", e.getX(), e.getY(), e.getZ()); }

    public static void start(Net.Replay r) {
        stop();
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        tracks = r.tracks();
        killer = r.killer();
        victim = r.victim();
        length = tracks.stream().mapToInt(t -> t.frames().size()).max().orElse(0);
        tick = shots = 0;
        for (Track t : tracks) {
            Ghost g = new Ghost(level, t.player(), t.name());
            for (int i = 0; i < ARMOR.length; i++) g.setItemSlot(ARMOR[i], t.armor().get(i));
            Frame first = t.frames().getFirst();
            g.place(first.at(), first.yaw(), first.pitch(), first.body(), true);
            ghosts.add(g);
            level.addEntity(g);
        }
        shoulder = new Ghost(level, tracks.get(killer).player(), "camera");
        aimCamera(true);
    }

    static void stop() {
        for (Ghost g : ghosts) if (g.level() instanceof ClientLevel level) level.removeEntity(g.getId(), Entity.RemovalReason.DISCARDED);
        ghosts.clear();
        tracks = List.of();
        shoulder = null;
    }

    static void tick() {
        if (!isPlaying() || Minecraft.getInstance().isPaused()) return;
        tick++;
        for (int i = 0; i < ghosts.size(); i++) {
            List<Frame> frames = tracks.get(i).frames();
            int at = tick - (length - frames.size());
            if (at >= 0 && at < frames.size()) ghosts.get(i).act(frames.get(at));
            else if (at >= frames.size() && i == victim) ghosts.get(i).die();
        }
        aimCamera(false);
    }

    private static void aimCamera(boolean jump) {
        Ghost k = ghosts.get(killer), v = ghosts.get(victim);
        Vec3 eye = k.position().add(0, k.getEyeHeight(k.getPose()), 0), toVictim = v.position().add(0, 1, 0).subtract(eye), aimed = k.getLookAngle();
        double turn = k.shown ? Mth.smoothstep(Mth.clamp((toVictim.normalize().dot(aimed) - AIMED_AWAY) / (AIMED_AT - AIMED_AWAY), 0, 1)) : 1;
        Vec3 look = aimed.lerp(toVictim.normalize(), turn).normalize(), side = look.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 wanted = eye.add(look.scale(-BACK)).add(side.scale(RIGHT)).add(0, UP, 0);
        var hit = k.level().clip(new ClipContext(eye, wanted, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, k));
        Vec3 at = eye.lerp(wanted, Math.max(0, 1 - WALL_GAP / eye.distanceTo(wanted)) * hit.getLocation().distanceTo(eye) / eye.distanceTo(wanted));
        Vec3 aim = eye.add(look.scale(Mth.lerp(turn, AIM_FAR, toVictim.length()))).subtract(at);
        float yaw = (float) Math.toDegrees(Mth.atan2(-aim.x, aim.z)), pitch = (float) -Math.toDegrees(Mth.atan2(aim.y, aim.horizontalDistance()));
        if (!jump) shoulder.setOldPosAndRot();
        shoulder.place(at.subtract(0, shoulder.getEyeHeight(Pose.STANDING), 0), yaw, pitch, yaw, jump);
    }
}
