package games.gungames.client;

import com.tacz.guns.client.input.InteractKey;
import games.gungames.core.FogPayload;
import games.gungames.core.Freeze;
import games.gungames.modes.br.Guard;
import games.gungames.range.Target;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ToastAddEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.util.TriState;
import xiao.battleroyale.client.renderer.gui.GameInfoRenderer;
import xiao.battleroyale.client.renderer.gui.TeamInfoRenderer;
import xiao.battleroyale.client.renderer.level.SpectatePlayerRenderer;
import xiao.battleroyale.client.renderer.level.TeamMemberRenderer;

public final class ClientEvents {
    private static final float NEAR = 4, FAR = 38;

    public static void register(IEventBus bus, IEventBus modBus) {
        modBus.addListener(Hud::register);
        modBus.addListener(Keys::register);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerEntityRenderer(Guard.TYPE.get(), NpcRenderer::new);
            e.registerEntityRenderer(Target.TYPE.get(), NpcRenderer::new);
        });
        bus.addListener((ClientTickEvent.Pre e) -> FollowCamera.beforeKeys(Minecraft.getInstance()));
        bus.addListener((ClientTickEvent.Post e) -> {
            Darkness.tick(Minecraft.getInstance());
            AimSync.tick(Minecraft.getInstance().player);
            Hud.tick();
            Replay.tick();
            FollowCamera.tick(Minecraft.getInstance());
            Minimap.tick(Minecraft.getInstance());
            ShotHints.tick(Minecraft.getInstance());
        });
        if (ModList.get().isLoaded("e4mc")) PublicAddress.set(false);
        bus.addListener(LanScreen::init);
        bus.addListener(SlideInput::update);
        FarMoves.register(bus);
        Darkness.register(bus);
        bus.addListener((RenderPlayerEvent.Pre e) -> { if (Replay.hides(e.getEntity())) e.setCanceled(true); });
        bus.addListener((RenderNameTagEvent e) -> { if (e.getEntity() instanceof Replay.Ghost) e.setCanRender(TriState.FALSE); });
        bus.addListener((CalculateDetachedCameraDistanceEvent e) -> { if (Replay.isPlaying()) e.setDistance(0); });
        bus.addListener((ViewportEvent.RenderFog e) -> {
            if (!FogPayload.active) return;
            e.setNearPlaneDistance(Math.min(NEAR, e.getNearPlaneDistance()));
            e.setFarPlaneDistance(Math.min(FAR, e.getFarPlaneDistance()));
            e.setCanceled(true);
        });
        bus.addListener((ViewportEvent.ComputeFogColor e) -> {
            if (!FogPayload.active) return;
            e.setRed(0.68f);
            e.setGreen(0.71f);
            e.setBlue(0.74f);
        });
        bus.addListener((ComputeFovModifierEvent e) -> { if (Freeze.isFrozen(e.getPlayer())) e.setNewFovModifier(1); });
        bus.addListener((ToastAddEvent e) -> { if (e.getToast() instanceof RecipeToast || e.getToast() instanceof AdvancementToast) e.setCanceled(true); });
        bus.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> {
            hideCbrHud();
            openChestsWithRightClick();
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            FogPayload.active = false;
            Darkness.set(false);
            Hud.clear();
            FollowCamera.clear();
            SlideInput.clear();
            Minimap.clear();
            ShotHints.clear();
        });
    }

    /** Our sidebar already shows who is alive, and every match is solo. */
    private static void hideCbrHud() {
        GameInfoRenderer.get().setDisplayAlive(false);
        TeamInfoRenderer.get().setDisplayTeam(false);
        TeamMemberRenderer.get().setEnableTeamZone(false);
        SpectatePlayerRenderer.get().setEnableSpectateRender(false);
    }

    /** With a gun in hand TaCZ only opens chests with its interact key (O by default) unless that key is also the use key. */
    private static void openChestsWithRightClick() {
        if (!InteractKey.INTERACT_KEY.isDefault()) return;
        InteractKey.INTERACT_KEY.setKey(Minecraft.getInstance().options.keyUse.getKey());
        KeyMapping.resetMapping();
    }
}
