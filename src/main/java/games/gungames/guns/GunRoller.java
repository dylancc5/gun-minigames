package games.gungames.guns;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.gun.FireMode;
import com.tacz.guns.api.item.attachment.AttachmentType;
import com.tacz.guns.api.item.builder.AttachmentItemBuilder;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import com.tacz.guns.resource.pojo.data.gun.Bolt;
import com.tacz.guns.resource.pojo.data.gun.GunData;
import com.tacz.guns.util.AttachmentDataUtils;
import games.gungames.core.Tuning;
import games.gungames.core.Twist;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** The single source of random guns. One per match, driven by the match's seeded random. */
public final class GunRoller {
    private final GunCatalog catalog;
    private final GunHistory history;
    private final Tuning tuning;
    private final Twist twist;
    private final RandomSource rng;
    private final HolderLookup.Provider registries;
    private final Set<Gun> usedThisMatch = new HashSet<>();
    private final Map<AttachmentType, List<ResourceLocation>> attachments = new EnumMap<>(AttachmentType.class);

    public GunRoller(GunCatalog catalog, GunHistory history, Tuning tuning, Twist twist, RandomSource rng, HolderLookup.Provider registries) {
        this.catalog = catalog;
        this.history = history;
        this.tuning = tuning;
        this.twist = twist;
        this.rng = rng;
        this.registries = registries;
        TimelessAPI.getAllCommonAttachmentIndex().stream()
                .filter(e -> !tuning.bannedAttachments.contains(e.getKey().toString()))
                .sorted(Comparator.comparing(e -> e.getKey().toString()))
                .forEach(e -> attachments.computeIfAbsent(e.getValue().getType(), t -> new ArrayList<>()).add(e.getKey()));
    }

    /** Picks a gun matching the filter, preferring ones unseen this match and in recent matches. */
    public Gun pick(Predicate<Gun> filter) {
        List<Gun> pool = pool();
        List<Gun> wanted = pool.stream().filter(filter).toList();
        if (wanted.isEmpty()) wanted = pool;
        List<Gun> fresh = wanted.stream().filter(g -> !usedThisMatch.contains(g)).toList();
        List<Gun> from = fresh.isEmpty() ? wanted : fresh;
        double total = from.stream().mapToDouble(history::weight).sum();
        double roll = rng.nextDouble() * total;
        Gun chosen = from.getLast();
        for (Gun g : from) {
            roll -= history.weight(g);
            if (roll < 0) {
                chosen = g;
                break;
            }
        }
        usedThisMatch.add(chosen);
        history.used(chosen);
        return chosen;
    }

    public Gun pickTier(int tier) { return pick(g -> g.tier() == tier, tier); }

    /** A gun matching the filter, or one as close to {@code tier} as this twist allows. */
    public Gun pick(Predicate<Gun> filter, int tier) {
        if (pool().stream().anyMatch(filter)) return pick(filter);
        int closest = pool().stream().map(Gun::tier).filter(t -> t != Gun.SPECIAL).min(Comparator.comparingInt(t -> Math.abs(t - tier))).orElse(tier);
        return pick(g -> g.tier() == closest);
    }

    /** Every gun this match can hand out. */
    public List<Gun> pool() {
        return catalog.guns.stream().filter(g -> twist.allows(g.type())).toList();
    }

    /** Builds the gun with exactly these attachments and a full magazine. */
    public ItemStack build(Gun gun, List<ResourceLocation> with) {
        ItemStack stack = bare(gun);
        with.forEach(id -> IGun.getIGunOrNull(stack).installAttachment(registries, stack, attachment(id)));
        refill(stack);
        return stack;
    }

    public static ItemStack attachment(ResourceLocation id) { return AttachmentItemBuilder.create().setId(id).build(); }

    public List<ResourceLocation> fitting(Gun gun, AttachmentType type) { return fitting(bare(gun), type); }

    private List<ResourceLocation> fitting(ItemStack gun, AttachmentType type) {
        IGun api = IGun.getIGunOrNull(gun);
        if (!attachments.containsKey(type) || !api.allowAttachmentType(gun, type)) return List.of();
        return attachments.get(type).stream().filter(id -> api.allowAttachment(gun, attachment(id))).toList();
    }

    private ItemStack bare(Gun gun) {
        GunData data = TimelessAPI.getCommonGunIndex(gun.id()).orElseThrow().getGunData();
        return GunItemBuilder.create().setId(gun.id()).setFireMode(data.getFireModeSet().getFirst()).build(registries);
    }

    /** Builds the gun with random fitting attachments and a full magazine. */
    public ItemStack build(Gun gun) {
        ItemStack stack = bare(gun);
        IGun api = IGun.getIGunOrNull(stack);
        for (AttachmentType type : AttachmentType.values()) {
            if (!attachments.containsKey(type) || !api.allowAttachmentType(stack, type) || rng.nextFloat() >= tuning.attachmentChance) continue;
            List<ItemStack> fits = attachments.get(type).stream()
                    .map(id -> AttachmentItemBuilder.create().setId(id).build())
                    .filter(a -> api.allowAttachment(stack, a)).toList();
            if (!fits.isEmpty()) api.installAttachment(registries, stack, fits.get(rng.nextInt(fits.size())));
        }
        refill(stack);
        return stack;
    }

    /** This gun with this one attachment. */
    public ItemStack build(ResourceLocation gun, ResourceLocation attachment) {
        GunData data = TimelessAPI.getCommonGunIndex(gun).orElseThrow().getGunData();
        ItemStack stack = GunItemBuilder.create().setId(gun).setFireMode(data.getFireModeSet().getFirst()).build(registries), extra = AttachmentItemBuilder.create().setId(attachment).build();
        if (!IGun.getIGunOrNull(stack).allowAttachment(stack, extra)) throw new IllegalArgumentException(attachment + " doesn't fit " + gun);
        IGun.getIGunOrNull(stack).installAttachment(registries, stack, extra);
        refill(stack);
        return stack;
    }

    /** Full magazine plus {@code spareMags} built into the gun, so no loose ammo is needed. */
    public ItemStack withReserve(ItemStack gun, int spareMags) {
        IGun api = IGun.getIGunOrNull(gun);
        int reserve = Math.max(1, magazine(gun) * spareMags);
        api.setMaxDummyAmmoAmount(gun, reserve);
        api.setDummyAmmoAmount(gun, reserve);
        api.setAttachmentLock(gun, true);
        return gun;
    }

    /** Full magazines and reserves for every gun the player carries. */
    public static void refillAll(ServerPlayer p) {
        for (ItemStack s : p.getInventory().items) if (IGun.getIGunOrNull(s) != null) refill(s);
        topUpReserve(p);
    }

    /** Refills the built-in reserve of every gun the player carries. */
    public static void topUpReserve(ServerPlayer p) {
        for (ItemStack s : p.getInventory().items) {
            IGun api = IGun.getIGunOrNull(s);
            if (api != null && api.getDummyAmmoAmount(s) < api.getMaxDummyAmmoAmount(s)) api.setDummyAmmoAmount(s, api.getMaxDummyAmmoAmount(s));
        }
    }

    public static int magazine(ItemStack gun) {
        ResourceLocation id = IGun.getIGunOrNull(gun).getGunId(gun);
        return AttachmentDataUtils.getAmmoCountWithAttachment(gun, TimelessAPI.getCommonGunIndex(id).orElseThrow().getGunData());
    }

    public static void refill(ItemStack gun) {
        IGun api = IGun.getIGunOrNull(gun);
        api.setCurrentAmmoCount(gun, magazine(gun));
        api.setBulletInBarrel(gun, true);
    }

    public static boolean isSemiAutomatic(Gun gun) {
        return TimelessAPI.getCommonGunIndex(gun.id()).orElseThrow().getGunData().getFireModeSet().contains(FireMode.SEMI);
    }

    /** No bullets anywhere, nothing to reload from, and one shot per click. */
    public static void emptyForSingleShots(ItemStack gun) {
        IGun api = IGun.getIGunOrNull(gun);
        api.setFireMode(gun, FireMode.SEMI);
        api.setCurrentAmmoCount(gun, 0);
        api.setBulletInBarrel(gun, false);
        api.setMaxDummyAmmoAmount(gun, 0);
        api.setDummyAmmoAmount(gun, 0);
        api.setAttachmentLock(gun, true);
    }

    /** Shots left before a reload. */
    public static int loaded(ItemStack gun) {
        IGun api = IGun.getIGunOrNull(gun);
        return api.getCurrentAmmoCount(gun) + (api.hasBulletInBarrel(gun) ? 1 : 0);
    }

    /** One more shot, chambered if the chamber is empty. Open-bolt guns fire straight from the magazine. */
    public static void addBullet(ItemStack gun) {
        IGun api = IGun.getIGunOrNull(gun);
        boolean hasChamber = TimelessAPI.getCommonGunIndex(api.getGunId(gun)).orElseThrow().getGunData().getBolt() != Bolt.OPEN_BOLT;
        if (hasChamber && !api.hasBulletInBarrel(gun)) api.setBulletInBarrel(gun, true);
        else api.setCurrentAmmoCount(gun, api.getCurrentAmmoCount(gun) + 1);
    }

    public static List<String> attachmentsOn(ItemStack gun) {
        IGun api = IGun.getIGunOrNull(gun);
        if (api == null) return List.of();
        List<String> out = new ArrayList<>();
        for (AttachmentType type : AttachmentType.values()) {
            if (type == AttachmentType.NONE) continue;
            String id = api.getAttachmentId(gun, type).toString();
            if (!id.equals("tacz:empty")) out.add(id);
        }
        return out;
    }
}
