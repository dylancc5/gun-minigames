package games.gungames.client;

import games.gungames.maps.Maps;
import games.gungames.core.Hub;
import com.tacz.guns.api.item.IGun;
import games.gungames.GunGames;
import games.gungames.core.Net;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** Our own on-screen text, sized from the window height so the GUI scale setting can't blow it up. */
public final class Hud {
    /** Text height as a share of the window height. */
    private static final float BIG = 0.034f, SMALL = 0.022f;
    private static final float BANNER_Y = 0.16f, CARD_Y = 0.62f, CHALLENGE_Y = 0.54f, MAX_WIDTH = 0.8f;
    private static final int LINE = 9, FADE_IN = 4, FADE_OUT = 8;
    private static final int WHITE = 0xFFFFFF, GRAY = 0xB8B8B8;
    private static final int PANEL = 0x90101018, PANEL_MARGIN = 4;

    private static Net.Banner banner;
    private static int age;

    static void register(RegisterGuiLayersEvent e) {
        e.registerBelowAll(ResourceLocation.fromNamespaceAndPath(GunGames.ID, "ammo_plate"), (g, t) -> drawAmmoPlate(g));
        e.registerAbove(VanillaGuiLayers.HOTBAR, Minimap.LAYER, Minimap::draw);
        e.registerBelow(Minimap.LAYER, ResourceLocation.fromNamespaceAndPath(GunGames.ID, "shot_hints"), ShotHints::draw);
        e.registerAbove(VanillaGuiLayers.TITLE, ResourceLocation.fromNamespaceAndPath(GunGames.ID, "text"), Hud::drawText);
    }

    /** TaCZ writes the ammo count in plain white, which snow swallows. */
    private static void drawAmmoPlate(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.isSpectator() || IGun.getIGunOrNull(mc.player.getMainHandItem()) == null) return;
        g.fill(g.guiWidth() - 121, g.guiHeight() - 47, g.guiWidth() - 20, g.guiHeight() - 19, 0x60000000);
    }

    /** A banner that replaces another one appears at once instead of fading in again. */
    public static void show(Net.Banner b) {
        age = banner == null ? 0 : FADE_IN;
        banner = b;
    }

    public static String describe() { return banner == null ? "|" : banner.title().getString() + "|" + banner.subtitle().getString(); }

    static void clear() { banner = null; }

    static void tick() { if (banner != null && ++age > FADE_IN + banner.stay() + FADE_OUT) banner = null; }

    private static void drawText(GuiGraphics g, DeltaTracker time) {
        var keys = Minecraft.getInstance().options;
        if (keys.hideGui) return;
        if (banner != null && !keys.keyPlayerList.isDown()) {
            float t = age + time.getGameTimeDeltaPartialTick(false);
            float alpha = Math.min(t / FADE_IN, (FADE_IN + banner.stay() + FADE_OUT - t) / FADE_OUT);
            float y = line(g, banner.title(), BANNER_Y * g.guiHeight(), BIG, WHITE, alpha, false);
            line(g, banner.subtitle(), y, SMALL, WHITE, alpha, false);
        }
        if (canChallenge()) line(g, Component.literal("Right-click to challenge"), CHALLENGE_Y * g.guiHeight(), SMALL, WHITE, 1, true);
        Net.Camera view = FollowCamera.current();
        if (view.view() == Net.View.OFF) return;
        float y = CARD_Y * g.guiHeight();
        if (view.view() == Net.View.KILL_CAM) y = line(g, Component.literal("Killed by"), y, SMALL, GRAY, 1, true);
        y = line(g, view.title(), y, BIG, WHITE, 1, true);
        y = line(g, view.detail(), y, SMALL, WHITE, 1, true);
        line(g, switch (view.view()) {
            case KILL_CAM -> hint(Keys.SKIP.getTranslatedKeyMessage(), "Skip");
            case SPECTATE -> hint(keys.keyAttack.getTranslatedKeyMessage(), "Next player").append("   ").append(hint(keys.keyShift.getTranslatedKeyMessage(), "Free camera"));
            default -> hint(keys.keyAttack.getTranslatedKeyMessage(), "Follow player");
        }, y, SMALL, GRAY, 1, true);
    }

    public static boolean canChallenge() {
        Minecraft mc = Minecraft.getInstance();
        return mc.screen == null && mc.player != null && Hub.isChallengeClick(mc.player, mc.crosshairPickEntity) && Hub.holdsLobbyItem(mc.player) && Maps.LOBBY.arena().bounds().contains(mc.player.position());
    }

    private static net.minecraft.network.chat.MutableComponent hint(Component key, String action) {
        return Component.literal("[").append(key).append("] " + action);
    }

    /** Draws centered text at y and returns the y below it. */
    private static float line(GuiGraphics g, Component text, float y, float size, int color, float alpha, boolean panel) {
        Font font = Minecraft.getInstance().font;
        int width = font.width(text);
        if (width == 0) return y;
        var window = Minecraft.getInstance().getWindow();
        float pixels = Math.max(1, Math.round(window.getHeight() * size / LINE));
        float scale = Math.min((float) (pixels / window.getGuiScale()), MAX_WIDTH * g.guiWidth() / width);
        int a = Mth.clamp((int) (alpha * 255), 0, 255);
        if (a > 8) {
            g.pose().pushPose();
            g.pose().translate(g.guiWidth() / 2f - width * scale / 2, y, 0);
            g.pose().scale(scale, scale, 1);
            if (panel) g.fill(-PANEL_MARGIN, -2, width + PANEL_MARGIN, LINE + 1, PANEL);
            g.drawString(font, text, 0, 0, a << 24 | color, true);
            g.pose().popPose();
        }
        return y + (LINE + 3) * scale;
    }
}
