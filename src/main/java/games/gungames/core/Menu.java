package games.gungames.core;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** A three-row click menu. Subclasses fill it in {@link #draw}; every click redraws. */
public abstract class Menu {
    private static final int SIZE = 27;
    private final String title;
    private final Map<ServerPlayer, View> open = new HashMap<>();

    protected Menu(String title) { this.title = title; }

    protected abstract void draw(ServerPlayer viewer, Canvas c);

    /** Closed by the viewer, replaced by another menu, or disconnected. */
    protected void onClose(ServerPlayer viewer) { }

    /** The menu of ours this player has open. */
    public static @Nullable Menu openFor(ServerPlayer p) { return p.containerMenu instanceof View v ? v.owner() : null; }

    public final void show(ServerPlayer p) {
        p.openMenu(new SimpleMenuProvider((id, inv, who) -> {
            View v = new View(id, inv, p);
            open.put(p, v);
            v.redraw();
            return v;
        }, Component.literal(title)));
    }

    public final void redrawAll() { open.values().forEach(View::redraw); }

    public final void closeAll() {
        for (ServerPlayer p : java.util.List.copyOf(open.keySet())) {
            if (p.containerMenu == open.get(p)) p.closeContainer();
        }
        open.clear();
    }

    public static ItemStack icon(ItemLike item, String name, String... lore) {
        return label(new ItemStack(item), name, lore);
    }

    public static ItemStack label(ItemStack s, String name, String... lore) {
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(st -> st.withItalic(false).withColor(ChatFormatting.WHITE)));
        s.set(DataComponents.LORE, new ItemLore(Arrays.stream(lore)
                .<Component>map(l -> Component.literal(l).withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GRAY))).toList()));
        return s;
    }

    public static final class Canvas {
        private final SimpleContainer items = new SimpleContainer(SIZE);
        private final Map<Integer, Consumer<ServerPlayer>> clicks = new HashMap<>();

        public void put(int slot, ItemStack stack, Consumer<ServerPlayer> onClick) {
            items.setItem(slot, stack);
            clicks.put(slot, onClick);
        }
    }

    private final class View extends ChestMenu {
        private final ServerPlayer viewer;
        private Map<Integer, Consumer<ServerPlayer>> clicks = Map.of();

        View(int id, Inventory inv, ServerPlayer viewer) {
            super(MenuType.GENERIC_9x3, id, inv, new SimpleContainer(SIZE), 3);
            this.viewer = viewer;
        }

        Menu owner() { return Menu.this; }

        void redraw() {
            Canvas c = new Canvas();
            draw(viewer, c);
            clicks = c.clicks;
            for (int i = 0; i < SIZE; i++) getContainer().setItem(i, c.items.getItem(i));
        }

        @Override public void clicked(int slot, int button, ClickType type, Player player) {
            Consumer<ServerPlayer> action = clicks.get(slot);
            if (action != null) {
                action.accept(viewer);
                redrawAll();
            }
            sendAllDataToRemote();
        }

        @Override public ItemStack quickMoveStack(Player p, int i) { return ItemStack.EMPTY; }
        @Override public boolean stillValid(Player p) { return true; }

        @Override public void removed(Player p) {
            super.removed(p);
            open.remove(viewer, this);
            onClose(viewer);
        }
    }
}
