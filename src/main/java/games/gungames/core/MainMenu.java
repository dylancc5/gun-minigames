package games.gungames.core;

import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerPlayer;

public final class MainMenu extends Menu {
    private static final int RANGE = 22;
    private final Hub hub;

    public MainMenu(Hub hub) {
        super("Pick a mode");
        this.hub = hub;
    }

    @Override protected void draw(ServerPlayer viewer, Canvas c) {
        int slot = 10;
        for (Mode m : Mode.values()) {
            c.put(slot++, icon(m.icon, m.title, m.blurb), p -> {
                p.closeContainer();
                hub.choose(p, m);
            });
        }
        c.put(RANGE, icon(Items.TARGET, "Shooting range", "Practice and high scores"), p -> {
            p.closeContainer();
            hub.range.enter(p);
        });
    }
}
