package games.gungames.client;

import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.client.input.AimKey;
import com.tacz.guns.config.client.RenderConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Blackout on this side: pitch black without block light, whatever the brightness setting, and a scope that lowers itself when its battery is empty. */
public final class Darkness {
    private static final ResourceLocation LIGHT_TABLE = ResourceLocation.withDefaultNamespace("dynamic/light_map_1");
    private static final float USABLE = 0.2f;
    private static boolean on, empty;

    public static void set(boolean dark) {
        on = dark;
        empty = false;
        if (!dark) return;
        RenderConfig.EXPERIMENTAL_SCOPE_LENS.set(true);
        RenderConfig.SCOPE_THERMAL_ENABLE.set(true);
    }

    public static boolean isOn() { return on; }

    static void tick(Minecraft mc) {
        if (!on || mc.player == null) return;
        mc.getEntityRenderDispatcher().setRenderHitBoxes(false);
        empty = mc.player.experienceProgress < (empty ? USABLE : 0.001f);
        if (!empty) return;
        AimKey.AIM_KEY.setDown(false);
        if (IClientPlayerGunOperator.fromLocalPlayer(mc.player).isAim()) IClientPlayerGunOperator.fromLocalPlayer(mc.player).aim(false);
    }

    static void register(IEventBus bus) { bus.addListener((ViewportEvent.ComputeCameraAngles e) -> { if (on) darken(Minecraft.getInstance()); }); }

    /** Replaces the game's light table after it was worked out for this frame. The kill cam is fully lit. */
    private static void darken(Minecraft mc) {
        if (!(mc.getTextureManager().getTexture(LIGHT_TABLE) instanceof DynamicTexture table) || table.getPixels() == null) return;
        for (int block = 0; block < 16; block++) {
            float light = Replay.isPlaying() ? 0.9f : (float) Math.pow(Math.min(1, block / 11f), 1.2);
            int color = 0xFF000000 | (int) (light * light * 200) << 16 | (int) (light * 225) << 8 | (int) (light * 255);
            for (int sky = 0; sky < 16; sky++) table.getPixels().setPixelRGBA(block, sky, color);
        }
        table.upload();
    }
}
