package games.gungames.client;

import games.gungames.core.Freeze;
import games.gungames.core.Net;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Run, then crouch: a burst along the way you are running that slows to running speed. A press in the air or just before the
 * cooldown ends counts as soon as a slide is possible. Jumping out keeps the speed; running into a wall ends it.
 */
public final class SlideInput {
    private static final float END_SPEED = 0.26f;
    private static final int REMEMBER_PRESS = 10;
    /** Below this share of the expected distance, something is in the way. */
    private static final double STUCK = 0.35;
    private static final Net.SlideRules NOT_ALLOWED = new Net.SlideRules(0, 0, 0);

    private static Net.SlideRules rules = NOT_ALLOWED;
    private static int sliding, cooldown, pressed;
    private static boolean shiftWasDown, leaping;
    private static float speed;
    private static Vec3 direction = Vec3.ZERO, from = Vec3.ZERO;

    public static void allow(Net.SlideRules r) { rules = r; }
    /** Whether this world runs our games. */
    public static boolean isAllowed() { return rules.ticks() > 0; }

    static void clear() {
        rules = NOT_ALLOWED;
        sliding = cooldown = pressed = 0;
        leaping = false;
        SprintKeeper.clear();
    }

    static void update(MovementInputUpdateEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer p) || !isAllowed()) return;
        Input input = e.getInput();
        SprintKeeper.update(p, input);
        if (input.shiftKeyDown && !shiftWasDown) pressed = REMEMBER_PRESS;
        else if (pressed > 0 && !(input.shiftKeyDown && !p.onGround())) pressed--;
        shiftWasDown = input.shiftKeyDown;
        if (cooldown > 0) cooldown--;
        if (leaping) leap(p);
        if (pressed > 0 && canStart(p)) start(p);
        if (sliding > 0) slide(p, input);
    }

    private static boolean canStart(LocalPlayer p) {
        return sliding == 0 && cooldown == 0 && (p.isSprinting() || SprintKeeper.isWanted()) && p.onGround() && !blocked(p);
    }

    private static boolean blocked(LocalPlayer p) {
        return p.isSpectator() || p.getAbilities().flying || p.isInWater() || p.isPassenger() || Freeze.isFrozen(p) || FollowCamera.isFollowing();
    }

    private static void start(LocalPlayer p) {
        Vec3 run = p.getDeltaMovement().multiply(1, 0, 1);
        direction = run.lengthSqr() > 1e-4 ? run.normalize() : Vec3.directionFromRotation(0, p.getYRot());
        pressed = 0;
        sliding = rules.ticks();
        cooldown = rules.ticks() + rules.cooldown();
        p.setSprinting(false);
        p.setForcedPose(Pose.CROUCHING);
        p.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1, 0.7f);
        PacketDistributor.sendToServer(new Net.Slide(true));
    }

    private static void slide(LocalPlayer p, Input input) {
        boolean stuck = sliding < rules.ticks() && p.position().subtract(from).dot(direction) < speed * STUCK;
        leaping = input.jumping && p.onGround() && !stuck;
        if (leaping || stuck || blocked(p)) {
            stop(p);
            return;
        }
        speed = Mth.lerp((float) sliding / rules.ticks(), END_SPEED, rules.speed());
        from = p.position();
        p.setDeltaMovement(direction.x * speed, p.getDeltaMovement().y, direction.z * speed);
        input.forwardImpulse = 0;
        input.leftImpulse = 0;
        if (--sliding == 0) stop(p);
    }

    /** The tick after takeoff, once the ground has stopped slowing the player. */
    private static void leap(LocalPlayer p) {
        leaping = false;
        if (!p.onGround()) p.setDeltaMovement(direction.x * speed, p.getDeltaMovement().y, direction.z * speed);
    }

    private static void stop(LocalPlayer p) {
        sliding = 0;
        p.setForcedPose(null);
        PacketDistributor.sendToServer(new Net.Slide(false));
    }
}
