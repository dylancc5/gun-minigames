package games.gungames.modes;

import com.tacz.guns.api.entity.IGunOperator;
import games.gungames.core.Hub;
import games.gungames.core.Kill;
import games.gungames.core.Match;
import games.gungames.core.Menu;
import games.gungames.core.Spot;
import games.gungames.core.Teams;
import games.gungames.guns.Gun;
import games.gungames.guns.GunNames;
import games.gungames.guns.GunRoller;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Everyone climbs the same ladder of random guns; a melee kill after the last gun wins. */
public final class GunGame extends Match {
    private record Rung(Gun gun, ItemStack stack) { }

    private static final int TIERS = 5, SPARE_MAGS = 3;
    private static final double ONE_HIT = 2000;

    private final List<Rung> ladder = new ArrayList<>();
    private PlayerTeam nameless;
    private final Map<UUID, Integer> levels = new HashMap<>();

    public GunGame(Hub hub, Setup setup) { super(hub, setup); }

    @Override protected PlayerTeam team(ServerPlayer p) { return nameless; }
    @Override protected boolean reveals() { return true; }
    @Override protected boolean regenerates() { return true; }

    @Override protected void onStart() {
        nameless = Teams.nameless(hub.server);
        for (Gun g : rollLadder()) {
            ladder.add(new Rung(g, roller.withReserve(roller.build(g), SPARE_MAGS)));
            log.offered(g.id().toString());
        }
        log.event("ladder", tick, Map.of("guns", ladder.stream().map(r -> r.gun.id().toString()).toList()));
        List<Spot> spots = new ArrayList<>(setup.arena().spawns());
        Collections.shuffle(spots, new Random(rng.nextLong()));
        int i = 0;
        for (ServerPlayer p : players()) {
            levels.put(p.getUUID(), 0);
            enter(p, spots.get(i++ % spots.size()));
        }
        title(players(), Component.literal("Gun Game"), Component.literal(ladder.size() + " guns, then the knife"), 40);
    }

    /** An even spread of tiers plus up to a couple of specials, shuffled so neighbors differ in type: a type filling over half of what is left goes next. */
    private List<Gun> rollLadder() {
        List<Gun> guns = new ArrayList<>();
        int regular = (int) roller.pool().stream().filter(g -> g.tier() != Gun.SPECIAL).count();
        int specials = Math.min(rng.nextInt(tuning.gunGameMaxSpecials + 1), roller.pool().size() - regular);
        int size = Math.min(tuning.gunGameGuns, regular + specials);
        for (int i = 0; i < size; i++) {
            int tier = i < specials ? Gun.SPECIAL : 1 + i % TIERS;
            Predicate<Gun> unused = g -> !guns.contains(g) && (g.tier() == Gun.SPECIAL) == (tier == Gun.SPECIAL);
            Predicate<Gun> wanted = unused.and(g -> g.tier() == tier);
            guns.add(roller.pick(roller.pool().stream().anyMatch(wanted) ? wanted : unused));
        }
        Collections.shuffle(guns, new Random(rng.nextLong()));
        List<Gun> ordered = new ArrayList<>();
        while (!guns.isEmpty()) {
            String last = ordered.isEmpty() ? "" : ordered.getLast().type();
            Map<String, Long> left = guns.stream().collect(Collectors.groupingBy(Gun::type, Collectors.counting()));
            int half = guns.size() / 2;
            Gun next = guns.stream().filter(g -> !g.type().equals(last)).max(Comparator.comparing(g -> left.get(g.type()) > half)).orElse(guns.getFirst());
            guns.remove(next);
            ordered.add(next);
        }
        return ordered;
    }

    private void enter(ServerPlayer p, Spot spot) {
        spawn(p, spot);
        equip(p);
    }

    private void respawn(ServerPlayer p) {
        enter(p, safestSpawn(players().stream().filter(o -> o != p && isFighting(o)).toList()));
        // The game applies knockback after the damage call that killed them, so it lands on the respawned player.
        after(1, p, () -> {
            p.setDeltaMovement(Vec3.ZERO);
            p.connection.send(new ClientboundSetEntityMotionPacket(p));
        });
    }

    private void equip(ServerPlayer p) {
        p.getInventory().clearContent();
        int level = level(p);
        if (level < ladder.size()) {
            p.getInventory().setItem(0, ladder.get(level).stack.copy());
            p.getInventory().setItem(1, knife());
        } else {
            p.getInventory().setItem(0, knife());
        }
        hold(p, 0);
    }

    static ItemStack knife() {
        ItemStack s = Menu.label(new ItemStack(Items.IRON_SWORD), "Knife");
        s.set(DataComponents.UNBREAKABLE, new Unbreakable(false));
        s.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder().add(Attributes.ATTACK_DAMAGE,
                new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, ONE_HIT, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND).build().withTooltip(false));
        return s;
    }

    private int level(ServerPlayer p) { return levels.get(p.getUUID()); }
    private boolean onKnife(ServerPlayer p) { return level(p) == ladder.size(); }
    private Component position(int level) { return level == ladder.size() ? Component.literal("Knife") : Component.literal(level + 1 + "/" + ladder.size()); }
    private Component weapon(int level) { return level == ladder.size() ? Component.literal("Knife") : GunNames.of(ladder.get(level).gun.id()); }

    @Override protected void onKill(Kill k) {
        ServerPlayer victim = k.victim(), killer = k.killer();
        say(KillFeed.line(k, ChatFormatting.WHITE, ChatFormatting.WHITE));
        boolean knifed = k.kind() == Kill.Kind.MELEE;
        if (killer != null && isFighting(killer)) killer.setHealth(killer.getMaxHealth());
        if (knifed && onKnife(killer)) {
            killCam(k, tuning.killCamTicks, () -> { });
            win(List.of(killer), "knife");
            return;
        }
        if (knifed && level(victim) > 0) {
            move(victim, -1);
            title(List.of(victim), Component.literal("Knifed").withStyle(ChatFormatting.RED), Component.literal("Back to ").append(position(level(victim))), 30);
        }
        boolean withOwnRung = killer != null && !onKnife(killer) && k.weapon().equals(ladder.get(level(killer)).gun.id().toString());
        if (withOwnRung) advance(killer);
        bench(victim);
        killCam(k, tuning.gunGameKillCamTicks, () -> respawn(victim));
    }

    private void move(ServerPlayer p, int by) {
        int level = levels.merge(p.getUUID(), by, Integer::sum);
        log.event("level", tick, Map.of("player", p.getScoreboardName(), "level", level, "change", by));
    }

    private void advance(ServerPlayer p) {
        move(p, 1);
        // A rocket can land after its shooter died; they get the new gun when they respawn.
        if (isFighting(p)) {
            equip(p);
            // TaCZ keeps firing with the previous gun's stats until a draw; the client only reports one after a round trip.
            IGunOperator.fromLivingEntity(p).draw(p::getMainHandItem);
        }
        sound(List.of(p), SoundEvents.PLAYER_LEVELUP, 1.4f);
        title(List.of(p), Component.empty(), position(level(p)).copy().withStyle(ChatFormatting.GOLD), 25);
        if (!onKnife(p)) return;
        List<ServerPlayer> others = players().stream().filter(o -> o != p).toList();
        say(Component.literal(p.getScoreboardName() + " is on the knife!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        title(others, Component.empty(), Component.literal(p.getScoreboardName() + " is on the knife!").withStyle(ChatFormatting.GOLD), 40);
        sound(others, SoundEvents.NOTE_BLOCK_BELL.value(), 0.7f);
    }

    @Override protected void onTick() {
        if (tick % 20 == 0) players().forEach(GunRoller::topUpReserve);
        if (tick < tuning.gunGameMinutes * 60L * 20) return;
        int best = players().stream().mapToInt(this::level).max().orElse(0);
        win(players().stream().filter(p -> level(p) == best).toList(), "time");
    }

    private void win(List<ServerPlayer> best, String reason) {
        boolean draw = best.size() != 1;
        title(players(), Component.literal(draw ? "Draw" : best.getFirst().getScoreboardName() + " wins").withStyle(ChatFormatting.GOLD), Component.empty(), 70);
        sound(players(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1);
        end(draw ? List.of() : best, draw ? "draw" : reason);
    }

    @Override protected boolean onLateJoin(ServerPlayer p) {
        levels.put(p.getUUID(), players().stream().filter(o -> o != p).mapToInt(this::level).min().orElse(0));
        respawn(p);
        return true;
    }

    @Override protected void onLeave(ServerPlayer p) {
        levels.remove(p.getUUID());
        if (players().size() == 1) win(List.copyOf(players()), "last player");
    }

    @Override protected String sidebarTitle() { return "Gun Game"; }

    @Override protected List<Component> sidebar(ServerPlayer viewer) {
        List<Component> out = new ArrayList<>();
        long left = Math.max(0, tuning.gunGameMinutes * 60L - tick / 20);
        out.add(Component.literal(String.format("%d:%02d", left / 60, left % 60)).withStyle(ChatFormatting.GRAY));
        players().stream().sorted(Comparator.comparingInt(this::level).reversed()).forEach(p -> out.add(Component.literal(p.getScoreboardName() + "  ")
                .withStyle(p == viewer ? ChatFormatting.WHITE : ChatFormatting.GRAY).append(position(level(p)).copy().withStyle(ChatFormatting.GOLD))));
        return out;
    }

    @Override protected List<Component> tab(ServerPlayer viewer) {
        List<Component> out = new ArrayList<>(List.of(labeled("Now", level(viewer))));
        if (!onKnife(viewer)) out.add(labeled("Next", level(viewer) + 1));
        return out;
    }

    private Component labeled(String label, int level) {
        return Component.literal(label + "  ").withStyle(ChatFormatting.GRAY).append(weapon(level).copy().withStyle(ChatFormatting.WHITE));
    }
}
