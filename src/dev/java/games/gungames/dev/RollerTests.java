package games.gungames.dev;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IAttachment;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.attachment.AttachmentType;
import com.mojang.logging.LogUtils;
import games.gungames.core.Tuning;
import games.gungames.core.Twist;
import games.gungames.guns.Gun;
import games.gungames.guns.GunCatalog;
import games.gungames.guns.GunHistory;
import games.gungames.guns.GunRoller;
import games.gungames.core.News;
import games.gungames.maps.Board;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@GameTestHolder("gungames")
@PrefixGameTestTemplate(false)
public final class RollerTests {
    private static final int ROLLS = 10_000, GUNS_PER_MATCH = 20;

    private static GunRoller roller(GameTestHelper t, GunCatalog c, GunHistory h, Twist twist, long seed) {
        return new GunRoller(c, h, new Tuning(), twist, RandomSource.create(seed), t.getLevel().registryAccess());
    }

    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void tenThousandRollsAreValid(GameTestHelper t) {
        GunCatalog catalog = new GunCatalog(new Tuning());
        GunHistory history = new GunHistory();
        Map<String, Integer> guns = new TreeMap<>();
        Set<String> looks = new HashSet<>(), attachmentsSeen = new HashSet<>();
        for (int match = 0; match < ROLLS / GUNS_PER_MATCH; match++) {
            history.nextMatch();
            GunRoller roller = roller(t, catalog, history, Twist.NONE, match);
            Set<Gun> inMatch = new HashSet<>();
            for (int i = 0; i < GUNS_PER_MATCH; i++) {
                Gun g = roller.pick(x -> true);
                t.assertTrue(inMatch.add(g), "repeated in one match: " + g.id());
                ItemStack s = roller.withReserve(roller.build(g), 5);
                check(t, g, s);
                guns.merge(g.id().toString(), 1, Integer::sum);
                List<String> on = GunRoller.attachmentsOn(s);
                attachmentsSeen.addAll(on);
                looks.add(g.id() + on.toString());
            }
        }
        List<String> never = catalog.guns.stream().map(g -> g.id().toString()).filter(id -> !guns.containsKey(id)).toList();
        t.assertTrue(never.isEmpty(), "guns that never appear: " + never);
        LogUtils.getLogger().info("ROLLER guns={} min={} max={} distinct builds={} attachments seen={} of {}", guns.size(),
                guns.values().stream().min(Integer::compare).get(), guns.values().stream().max(Integer::compare).get(), looks.size(),
                attachmentsSeen.size(), TimelessAPI.getAllCommonAttachmentIndex().size());
        List<String> unseen = TimelessAPI.getAllCommonAttachmentIndex().stream().map(e -> e.getKey().toString()).filter(a -> !attachmentsSeen.contains(a)).sorted().toList();
        LogUtils.getLogger().info("ROLLER attachments never seen: {}", unseen);
        t.succeed();
    }

    private static void check(GameTestHelper t, Gun g, ItemStack s) {
        IGun api = IGun.getIGunOrNull(s);
        t.assertTrue(api != null && api.getGunId(s).equals(g.id()), "not a gun: " + g.id());
        int mag = GunRoller.magazine(s);
        t.assertTrue(mag > 0 && api.getCurrentAmmoCount(s) == mag, g.id() + " ammo " + api.getCurrentAmmoCount(s) + " of " + mag);
        t.assertTrue(api.getDummyAmmoAmount(s) >= mag, g.id() + " has no reserve");
        for (AttachmentType type : AttachmentType.values()) {
            ItemStack a = api.getAttachment(t.getLevel().registryAccess(), s, type);
            if (a.isEmpty()) continue;
            t.assertTrue(IAttachment.getIAttachmentOrNull(a) != null && api.allowAttachment(s, a), g.id() + " has unfit " + a);
        }
    }

    @GameTest(template = "empty")
    public static void newsFitsItsBoard(GameTestHelper t) {
        List<String> changes = News.changes();
        t.assertTrue(!changes.isEmpty() && changes.size() <= News.CHANGES, "news.txt has " + changes.size() + " changes, room for " + News.CHANGES);
        for (String c : changes) {
            List<String> lines = Board.wrap(c);
            t.assertTrue(lines.size() <= Board.PER_SIGN && lines.stream().allMatch(l -> l.length() <= Board.WIDTH), "too long for a sign: " + c);
        }
        t.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void sameSeedSameGuns(GameTestHelper t) {
        GunCatalog c = new GunCatalog(new Tuning());
        List<List<String>> runs = new ArrayList<>();
        for (int run = 0; run < 2; run++) {
            GunRoller r = roller(t, c, new GunHistory(), Twist.NONE, 42);
            List<String> out = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                Gun g = r.pick(x -> true);
                out.add(g.id() + GunRoller.attachmentsOn(r.build(g)).toString());
            }
            runs.add(out);
        }
        t.assertTrue(runs.get(0).equals(runs.get(1)), "seed 42 gave two different sets");
        t.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void twistsLimitGunTypes(GameTestHelper t) {
        GunCatalog c = new GunCatalog(new Tuning());
        for (Twist twist : Twist.values()) {
            GunRoller r = roller(t, c, new GunHistory(), twist, 7);
            for (int i = 0; i < 60; i++) {
                Gun g = r.pickTier(1 + i % 5);
                t.assertTrue(twist.allows(g.type()), twist + " gave " + g.id());
            }
        }
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void printTiers(GameTestHelper t) {
        GunCatalog c = new GunCatalog(new Tuning());
        for (int tier = 1; tier <= Gun.SPECIAL; tier++) {
            int n = tier;
            LogUtils.getLogger().info("TIER {}: {}", tier, c.guns.stream().filter(g -> g.tier() == n).sorted(Comparator.comparingDouble(Gun::secondsToKill))
                    .map(g -> g.id().getPath() + "(" + g.type() + " " + Math.round(g.secondsToKill() * 100) / 100.0 + "s)").toList());
        }
        t.succeed();
    }
}
