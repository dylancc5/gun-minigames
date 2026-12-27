package games.gungames.core;

import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerPlayer;

public final class MainMenu extends Menu {
    /** Two rows of four, then 1v1 and the range below, halfway between the columns. */
    private static final int[] SLOTS = {1, 3, 5, 7, 10, 12, 14, 16, 20};
    private static final int RANGE = 24;
    private final Hub hub;

    public MainMenu(Hub hub) {
        super("Pick a mode");
        this.hub = hub;
    }

    @Override protected void draw(ServerPlayer viewer, Canvas c) {
        for (Mode m : Mode.values()) {
            c.put(SLOTS[m.ordinal()], icon(m.icon, m.title, m.blurb), p -> {
                p.closeContainer();
                hub.choose(p, m, Via.COMPASS);
            });
        }
        c.put(RANGE, icon(Items.TARGET, "Shooting range", "Practice and high scores"), p -> {
            p.closeContainer();
            hub.range.enter(p);
        });
    }
}
