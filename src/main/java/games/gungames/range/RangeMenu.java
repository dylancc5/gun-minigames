package games.gungames.range;

import com.tacz.guns.api.item.attachment.AttachmentType;
import games.gungames.core.Hub;
import games.gungames.core.MainMenu;
import games.gungames.core.Menu;
import games.gungames.guns.Gun;
import games.gungames.guns.GunNames;
import games.gungames.guns.GunRoller;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** What the compass opens at the range. */
public final class RangeMenu extends Menu {
    private static final int PER_PAGE = 18, BACK = 18, NEXT = 26;
    private static final List<AttachmentType> SLOTS = List.of(AttachmentType.SCOPE, AttachmentType.MUZZLE, AttachmentType.STOCK, AttachmentType.GRIP, AttachmentType.LASER, AttachmentType.EXTENDED_MAG);
    private static final ResourceLocation NONE = ResourceLocation.fromNamespaceAndPath("gungames", "none");
    private final Hub hub;
    private final Range range;

    public RangeMenu(Hub hub) {
        super("Range");
        this.hub = hub;
        range = hub.range;
    }

    @Override protected void draw(ServerPlayer viewer, Canvas c) {
        Gun daily = range.gunOfToday();
        c.put(10, icon(Items.IRON_SWORD, "Guns"), p -> new Types().show(p));
        c.put(12, icon(Items.SPYGLASS, "Attachments"), p -> new Slots().show(p));
        c.put(14, icon(Items.CLOCK, "60-second challenge", "Today: " + GunNames.of(daily.id()).getString()), p -> {
            p.closeContainer();
            range.challenge(p);
        });
        c.put(16, icon(Items.COMPASS, "Games"), p -> new MainMenu(hub).show(p));
        c.put(26, icon(Items.RED_BED, "Back to the lobby"), hub::toLobby);
    }

    /** Things to choose from, a page at a time, with a way back. */
    private abstract static class Pages<T> extends Menu {
        private final List<T> all;
        private int page;

        Pages(String title, List<T> all) {
            super(title);
            this.all = all;
        }

        abstract ItemStack icon(T thing);
        abstract void pick(ServerPlayer p, T thing);
        abstract void back(ServerPlayer p);

        @Override protected void draw(ServerPlayer viewer, Canvas c) {
            List<T> shown = all.subList(page * PER_PAGE, Math.min(all.size(), (page + 1) * PER_PAGE));
            for (int i = 0; i < shown.size(); i++) {
                T thing = shown.get(i);
                c.put(i, icon(thing), p -> pick(p, thing));
            }
            c.put(BACK, icon(Items.ARROW, "Back"), this::back);
            if (all.size() > PER_PAGE) c.put(NEXT, icon(Items.PAPER, "More"), p -> page = (page + 1) % Math.ceilDiv(all.size(), PER_PAGE));
        }
    }

    private final class Types extends Pages<String> {
        Types() { super("Guns", hub.catalog().guns.stream().map(Gun::type).distinct().sorted().toList()); }
        @Override ItemStack icon(String type) {
            Gun first = hub.catalog().guns.stream().filter(g -> g.type().equals(type)).findFirst().orElseThrow();
            return label(range.roller(0).build(first, List.of()), Component.translatable("tacz.type." + type + ".name").getString());
        }
        @Override void pick(ServerPlayer p, String type) { new Guns(type).show(p); }
        @Override void back(ServerPlayer p) { new RangeMenu(hub).show(p); }
    }

    private final class Guns extends Pages<Gun> {
        Guns(String type) { super("Guns", hub.catalog().guns.stream().filter(g -> g.type().equals(type)).toList()); }
        @Override ItemStack icon(Gun g) { return range.roller(0).build(g, List.of()); }
        @Override void pick(ServerPlayer p, Gun g) {
            range.choose(p, g, List.of());
            p.closeContainer();
        }
        @Override void back(ServerPlayer p) { new Types().show(p); }
    }

    private final class Slots extends Menu {
        Slots() { super("Attachments"); }

        @Override protected void draw(ServerPlayer viewer, Canvas c) {
            Range.Visitor v = range.visitor(viewer);
            if (v == null) return;
            int slot = 0;
            for (AttachmentType type : SLOTS) {
                List<ResourceLocation> fits = range.roller(0).fitting(v.gun, type);
                if (fits.isEmpty()) continue;
                ResourceLocation on = v.attachments.stream().filter(fits::contains).findFirst().orElse(null);
                ItemStack face = on == null ? icon(Items.GRAY_DYE, "None") : GunRoller.attachment(on);
                c.put(slot++, face, p -> new Fits(v, fits).show(p));
            }
            c.put(BACK, icon(Items.ARROW, "Back"), p -> new RangeMenu(hub).show(p));
        }
    }

    private final class Fits extends Pages<ResourceLocation> {
        private final Range.Visitor v;
        private final List<ResourceLocation> fits;

        Fits(Range.Visitor v, List<ResourceLocation> fits) {
            super("Attachments", Stream.concat(Stream.of(NONE), fits.stream()).toList());
            this.v = v;
            this.fits = fits;
        }

        @Override ItemStack icon(ResourceLocation id) { return id == NONE ? icon(Items.GRAY_DYE, "None") : GunRoller.attachment(id); }
        @Override void pick(ServerPlayer p, ResourceLocation id) {
            List<ResourceLocation> next = new ArrayList<>(v.attachments);
            next.removeAll(fits);
            if (id != NONE) next.add(id);
            range.choose(p, v.gun, next);
            back(p);
        }
        @Override void back(ServerPlayer p) { new Slots().show(p); }
    }
}
