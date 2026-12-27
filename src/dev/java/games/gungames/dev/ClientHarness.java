package games.gungames.dev;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.api.item.IGun;
import games.gungames.client.FollowCamera;
import games.gungames.client.Hud;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.lang.reflect.Method;
import java.util.ArrayDeque;

final class ClientHarness {
    private static Mailbox box;
    private static final ArrayDeque<String> CHAT = new ArrayDeque<>();
    private static int shootTicks;
    private static String lastShot = "";
    private static int walkTicks;
    private static int useTicks;
    private static int sneakTicks;
    private static int sprintTicks;
    private static int jumpTicks;
    private static String track;
    /** Every frame in which this player was really drawn, wherever the camera points. */
    private static String watched;
    private static final java.util.List<String> seen = new java.util.ArrayList<>();
    private static long pressed, fired;

    static void install() {
        NeoForge.EVENT_BUS.addListener((ClientChatReceivedEvent e) -> {
            CHAT.add(e.getMessage().getString());
            if (CHAT.size() > 200) CHAT.poll();
        });
        NeoForge.EVENT_BUS.addListener((com.tacz.guns.api.event.common.GunShootEvent e) -> { if (e.getLogicalSide().isClient() && e.getShooter() == Minecraft.getInstance().player && fired == 0) fired = System.nanoTime(); });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ClientTickEvent.Post e) -> tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre e) -> {
            if (watched == null || !e.getEntity().getScoreboardName().equals(watched) || e.getEntity().getId() < 0 || e.getEntity().isInvisibleTo(Minecraft.getInstance().player)) return;
            var at = e.getEntity().getPosition(e.getPartialTick());
            seen.add(String.format(java.util.Locale.ROOT, "%d %.2f %.2f %.2f", System.currentTimeMillis(), at.x, at.y, at.z));
        });
    }

    private static void tick(Minecraft mc) {
        if (box == null) {
            if (!(mc.screen instanceof TitleScreen)) return;
            box = new Mailbox(mc.gameDirectory.toPath().toAbsolutePath());
            LogUtils.getLogger().info("HARNESS client ready");
        }
        for (String line : box.poll()) {
            String[] p = line.split("\t", 2);
            String result;
            try {
                result = exec(mc, p[1]);
            } catch (Exception ex) {
                result = "ERROR " + ex;
            }
            box.reply(p[0], result);
        }
        LocalPlayer me = mc.player;
        if (me == null) return;
        if (track != null) aimAt(mc, track);
        if (watched != null) for (Player p : mc.level.players()) if (p.getScoreboardName().equals(watched)) p.noCulling = true;
        if (shootTicks > 0) {
            com.tacz.guns.client.gameplay.LocalPlayerSprint.stopSprint = true;
            shootTicks--;
            lastShot = String.valueOf(IClientPlayerGunOperator.fromLocalPlayer(me).shoot());
        }
        var aim = IClientPlayerGunOperator.fromLocalPlayer(me);
        if (com.tacz.guns.client.input.AimKey.AIM_KEY.isDown() && !aim.isAim()) aim.aim(true);
        mc.options.keyUp.setDown(walkTicks > 0);
        if (walkTicks > 0) walkTicks--;
        if (sneakTicks > 0) mc.options.keyShift.setDown(--sneakTicks > 0);
        if (sprintTicks > 0) mc.options.keySprint.setDown(--sprintTicks > 0);
        if (jumpTicks > 0) mc.options.keyJump.setDown(--jumpTicks > 0);
        if (useTicks > 0) mc.options.keyUse.setDown(--useTicks > 0);
    }

    private static void aimAt(Minecraft mc, String name) {
        for (Player p : mc.level.players()) {
            if (p.getGameProfile().getName().equals(name)) {
                mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, p.getEyePosition().subtract(0, 0.35, 0));
            }
        }
    }

    private static String exec(Minecraft mc, String line) throws ReflectiveOperationException {
        String[] a = line.split(" ", 2);
        String rest = a.length > 1 ? a[1] : "";
        LocalPlayer me = mc.player;
        switch (a[0]) {
            case "connect" -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(rest),
                    new ServerData("test", rest, ServerData.Type.OTHER), false, null);
            case "open" -> mc.createWorldOpenFlows().openWorld(rest, () -> { });
            case "lanscreen" -> mc.setScreen(new net.minecraft.client.gui.screens.ShareToLanScreen(null));
            case "widgets" -> {
                StringBuilder out = new StringBuilder();
                for (var w : mc.screen.children()) {
                    if (w instanceof net.minecraft.client.gui.components.EditBox box) out.append("box=").append(box.getValue()).append(';');
                    else if (w instanceof net.minecraft.client.gui.components.AbstractWidget x) out.append(x.getMessage().getString()).append(x.active ? "" : " (off)").append(';');
                }
                return out.toString();
            }
            case "widget" -> {
                for (var w : mc.screen.children()) {
                    if (w instanceof net.minecraft.client.gui.components.AbstractWidget x && x.getMessage().getString().startsWith(rest)) return "" + x.mouseClicked(x.getX() + 2, x.getY() + 2, 0);
                }
                return "missing";
            }
            case "tabnames" -> {
                StringBuilder out = new StringBuilder();
                for (var i : mc.getConnection().getOnlinePlayers()) out.append(i.getTabListDisplayName() == null ? "?" : i.getTabListDisplayName().getString()).append(';');
                return out.toString();
            }
            case "publish" -> {
                return "" + mc.getSingleplayerServer().publishServer(GameType.ADVENTURE, false, Integer.parseInt(rest));
            }
            case "cmd" -> me.connection.sendCommand(rest);
            case "say" -> me.connection.sendChat(rest);
            case "track" -> track = rest.isEmpty() ? null : rest;
            case "look" -> {
                String[] v = rest.split(" ");
                me.setYRot(Float.parseFloat(v[0]));
                me.setXRot(Float.parseFloat(v[1]));
            }
            case "shoot" -> shootTicks = Integer.parseInt(rest);
            case "attack" -> {
                for (Player p : mc.level.players()) if (p.getGameProfile().getName().equals(rest)) mc.gameMode.attack(me, p);
                me.swing(InteractionHand.MAIN_HAND);
            }
            case "melee" -> IClientPlayerGunOperator.fromLocalPlayer(me).melee();
            case "reload" -> IClientPlayerGunOperator.fromLocalPlayer(me).reload();
            case "aim" -> { com.tacz.guns.client.input.AimKey.AIM_KEY.setDown(Boolean.parseBoolean(rest)); IClientPlayerGunOperator.fromLocalPlayer(me).aim(Boolean.parseBoolean(rest)); }
            case "rmb" -> com.tacz.guns.client.input.AimKey.AIM_KEY.setDown(Boolean.parseBoolean(rest));
            case "walk" -> walkTicks = Integer.parseInt(rest);
            case "sneak" -> { sneakTicks = Integer.parseInt(rest); mc.options.keyShift.setDown(sneakTicks > 0); }
            case "sprint" -> { sprintTicks = Integer.parseInt(rest); mc.options.keySprint.setDown(sprintTicks > 0); }
            case "hop" -> { jumpTicks = Integer.parseInt(rest); mc.options.keyJump.setDown(jumpTicks > 0); }
            case "tab" -> mc.options.keyPlayerList.setDown(Boolean.parseBoolean(rest));
            case "scale" -> { mc.options.guiScale().set(Integer.parseInt(rest)); mc.resizeDisplay(); }
            case "size" -> { String[] v = rest.split(" "); mc.getWindow().setWindowed(Integer.parseInt(v[0]), Integer.parseInt(v[1])); }
            case "cam" -> {
                var cam = mc.getCameraEntity();
                return cam == null ? "none" : cam.getScoreboardName() + (cam instanceof Player p && mc.level.players().contains(p) ? "" : " stale") + " " + mc.options.getCameraType();
            }
            case "hud" -> { return Hud.describe() + "|" + me.experienceProgress * 20 + "|" + FollowCamera.current().view() + "|" + FollowCamera.current().title().getString() + "|" + FollowCamera.current().detail().getString(); }
            case "replay" -> { return games.gungames.client.Replay.describe(); }
            case "hints" -> { return games.gungames.client.ShotHints.describe(); }
            case "radar" -> { return games.gungames.client.Minimap.describe(); }
            case "hold" -> { String[] v = rest.split(" "); (v[0].equals("map") ? games.gungames.client.Keys.MAP : mc.options.keyUse).setDown(Boolean.parseBoolean(v[1])); }
            case "cooling" -> { return "" + me.getCooldowns().isOnCooldown(me.getMainHandItem().getItem()); }
            case "gunstate" -> { return "" + IClientPlayerGunOperator.fromLocalPlayer(me).shoot(); }
            case "key" -> KeyMapping.click((switch (rest) {
                case "skip" -> games.gungames.client.Keys.SKIP;
                case "map" -> games.gungames.client.Keys.MAP;
                case "jump" -> mc.options.keyJump;
                case "attack" -> mc.options.keyAttack;
                case "use" -> mc.options.keyUse;
                default -> throw new IllegalArgumentException(rest);
            }).getKey());
            case "watch" -> {
                watched = rest.isEmpty() ? null : rest;
                String frames = String.join(";", seen);
                seen.clear();
                return frames;
            }
            case "see" -> {
                StringBuilder out = new StringBuilder();
                for (Player p : mc.level.players()) {
                    if (p == me || p.getId() < 0) continue;
                    var team = p.getTeam();
                    boolean tag = team == null || switch (team.getNameTagVisibility()) {
                        case ALWAYS -> true;
                        case NEVER -> false;
                        case HIDE_FOR_OTHER_TEAMS -> me.getTeam() == null || team.isAlliedTo(me.getTeam());
                        case HIDE_FOR_OWN_TEAM -> me.getTeam() == null || !team.isAlliedTo(me.getTeam());
                    };
                    out.append(p.getScoreboardName()).append(tag ? " tag" : " notag").append(mc.shouldEntityAppearGlowing(p) ? " glow " : " dark ").append(p.getPose()).append(';');
                }
                return out.toString();
            }
            case "jump" -> me.jumpFromGround();
            case "slot" -> me.getInventory().selected = Integer.parseInt(rest);
            case "press" -> {
                KeyMapping.click(mc.options.keyUse.getKey());
                useTicks = rest.isEmpty() ? 1 : Integer.parseInt(rest);
                mc.options.keyUse.setDown(true);
            }
            case "mouse" -> {
                String[] v = rest.split(" ");
                mc.setWindowActive(true);
                Method press = MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class);
                press.setAccessible(true);
                if (v[1].equals("1")) { pressed = System.nanoTime(); fired = 0; }
                press.invoke(mc.mouseHandler, mc.getWindow().getWindow(), Integer.parseInt(v[0]), Integer.parseInt(v[1]), 0);
            }
            case "fired" -> { return fired == 0 ? "no" : "" + (fired - pressed) / 1_000_000; }
            case "lookat" -> {
                String[] v = rest.split(" ");
                me.lookAt(EntityAnchorArgument.Anchor.EYES, new net.minecraft.world.phys.Vec3(Double.parseDouble(v[0]), Double.parseDouble(v[1]), Double.parseDouble(v[2])));
            }
            case "quickmove" -> mc.gameMode.handleInventoryMouseClick(me.containerMenu.containerId,
                    Integer.parseInt(rest), 0, ClickType.QUICK_MOVE, me);
            case "drop" -> me.drop(true);
            case "use" -> mc.gameMode.useItem(me, InteractionHand.MAIN_HAND);
            case "useblock" -> {
                if (!(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit)) return "no block";
                return mc.gameMode.useItemOn(me, InteractionHand.MAIN_HAND, hit) + " " + hit.getBlockPos().toShortString();
            }
            case "click" -> mc.gameMode.handleInventoryMouseClick(me.containerMenu.containerId,
                    Integer.parseInt(rest), 0, ClickType.PICKUP, me);
            case "close" -> { if (me != null) me.closeContainer(); }
            case "respawn" -> me.respawn();
            case "disconnect" -> { mc.level.disconnect(); mc.disconnect(); mc.setScreen(new TitleScreen()); }
            case "shot" -> Screenshot.grab(mc.gameDirectory, rest + ".png", mc.getMainRenderTarget(), c -> { });
            case "dark" -> games.gungames.client.Darkness.set(Boolean.parseBoolean(rest));
            case "gamma" -> mc.options.gamma().set(Double.parseDouble(rest));
            case "quit" -> mc.stop();
            case "width" -> { return "" + mc.font.width(rest); }
            case "translate" -> { return net.minecraft.client.resources.language.I18n.get(rest); }
            case "fps" -> { return "" + mc.getFps(); }
            case "heap" -> {
                System.gc();
                return "" + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1_000_000;
            }
            case "chat" -> {
                String all = String.join("\n", CHAT);
                CHAT.clear();
                return all;
            }
            case "state" -> { return state(mc); }
            default -> { return "ERROR unknown " + a[0]; }
        }
        return "ok";
    }

    private static String state(Minecraft mc) {
        JsonObject o = new JsonObject();
        o.addProperty("screen", mc.screen == null ? "" : mc.screen.getClass().getSimpleName() + ":" + mc.screen.getTitle().getString());
        LocalPlayer me = mc.player;
        if (me == null) return o.toString();
        o.addProperty("x", me.getX());
        o.addProperty("y", me.getY());
        o.addProperty("z", me.getZ());
        o.addProperty("health", me.getHealth());
        o.addProperty("armor", me.getArmorValue());
        o.addProperty("mode", mc.gameMode.getPlayerMode().getName());
        o.addProperty("dim", me.level().dimension().location().toString());
        var held = me.getMainHandItem();
        o.addProperty("held", held.getHoverName().getString());
        o.addProperty("canChallenge", Hud.canChallenge());
        IGun gun = IGun.getIGunOrNull(held);
        if (gun != null) {
            o.addProperty("gun", gun.getGunId(held).toString());
            o.addProperty("ammo", gun.getCurrentAmmoCount(held));
        }
        o.addProperty("aiming", IClientPlayerGunOperator.fromLocalPlayer(me).isAim());
        o.addProperty("serverAiming", com.tacz.guns.api.entity.IGunOperator.fromLivingEntity(me).getSynIsAiming());
        o.addProperty("lastShot", lastShot);
        o.addProperty("serverAim", com.tacz.guns.api.entity.IGunOperator.fromLivingEntity(me).getSynAimingProgress());
        o.addProperty("sprinting", me.isSprinting());
        o.addProperty("ground", me.onGround());
        o.addProperty("pose", me.getPose().name());
        o.addProperty("gliding", me.isFallFlying());
        JsonArray inv = new JsonArray();
        for (int i = 0; i < me.getInventory().getContainerSize(); i++) {
            var s = me.getInventory().getItem(i);
            if (!s.isEmpty()) inv.add(i + "=" + s.getHoverName().getString() + " x" + s.getCount());
        }
        o.add("inv", inv);
        if (gun != null) o.addProperty("reserve", gun.getDummyAmmoAmount(held));
        if (mc.screen instanceof AbstractContainerScreen<?> s) {
            JsonArray slots = new JsonArray();
            for (var slot : s.getMenu().slots) {
                if (slot.hasItem()) slots.add(slot.index + "=" + slot.getItem().getHoverName().getString());
            }
            o.add("slots", slots);
        }
        return o.toString();
    }
}
