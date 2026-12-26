package games.gungames.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ShareToLanScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Fills in the same port every time, so a saved address keeps working, and adds the switch for a public address. */
final class LanScreen {
    private static final int PORT = 25565;

    static void init(ScreenEvent.Init.Post e) {
        if (!(e.getScreen() instanceof ShareToLanScreen screen)) return;
        e.getListenersList().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().ifPresent(box -> box.setValue(String.valueOf(PORT)));
        if (!ModList.get().isLoaded("e4mc")) return;
        e.addListener(CycleButton.onOffBuilder(PublicAddress.isOn())
                .create(screen.width / 2 - 155, 190, 310, Button.DEFAULT_HEIGHT, Component.literal("Public address"), (b, on) -> PublicAddress.set(on)));
    }
}
