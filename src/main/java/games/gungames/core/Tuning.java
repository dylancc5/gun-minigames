package games.gungames.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Every balance number, in config/gungames.json. Reloaded at the start of each match. */
public final class Tuning {
    private static final int VERSION = 4;
    /** Defaults each version replaced. A file saved before that version and still holding one gets the new default. */
    private static final Map<Integer, Map<String, Double>> OLD_DEFAULTS = Map.of(
            3, Map.of("killCamTicks", 60d, "gunGameKillCamTicks", 40d, "slideCooldownTicks", 30d, "tdmKills", 25d, "tdmMinutes", 8d, "tdmPickTicks", 40d),
            4, Map.of("brToughness", 4d, "regenDelayTicks", 100d, "regenPerSecond", 2d));

    public int version = VERSION;
    public int minPlayers = 2;
    public int voteSeconds = 20;
    public int spawnProtectionTicks = 20;
    /** Damage from other players is divided by this, so 2 makes ten hearts last like twenty. Storm, falls and healing are untouched. */
    public float toughness = 2;
    /** The same for battle royale. */
    public float brToughness = 4.6f;
    /** Most of a full health bar one battle royale headshot can take, unless a body shot takes more. */
    public float brHeadshotCap = 0.5f;
    public float fallDamage = 0.5f;
    public int pearlCharges = 2;
    public int pearlSeconds = 20;
    public int killCamTicks = 80;
    public int gunGameKillCamTicks = 50;
    /** In gun game and team deathmatch, how often outlines flash through walls, and for how long after a flash or a shot. */
    public int revealEverySeconds = 8;
    public int revealTicks = 20;
    public int shotRevealTicks = 40;
    /** How far away a loud shot still shows its direction at the edge of the screen, in blocks. */
    public int shotHintRange = 60;
    public int shotHintTicks = 30;
    /** The same for a hit, which shows from any distance. */
    public int hitHintTicks = 50;
    /** Blocks per tick at the start of a slide; sprinting is about 0.28. */
    public float slideSpeed = 0.62f;
    public int slideTicks = 14;
    public int slideCooldownTicks = 15;
    /** Automatic healing, which only gun game has: health points per second once nothing has hurt you for this long. */
    public int regenDelayTicks = 160;
    public float regenPerSecond = 1;
    /** How long the star a dead player leaves behind can be picked up. */
    public int starSeconds = 10;
    /** The part of the damage you deal to players that the Vampire twist heals. */
    public float vampireShare = 0.5f;
    public int tdmKills = 15;
    public int tdmMinutes = 5;
    /** Time to pick a loadout after the kill cam. */
    public int tdmPickTicks = 20;
    public int soloKills = 15;
    public int soloMinutes = 5;
    public int sharedGunSeconds = 60;
    public int kingPoints = 60;
    public int kingMinutes = 5;
    public int hillSeconds = 60;
    public int chamberKills = 15;
    public int chamberMinutes = 5;
    /** How long an empty gun waits for its next bullet. */
    public int chamberBulletSeconds = 7;
    /** Tags to hold at once in kill confirm. */
    public int tagGoal = 10;
    public int tagMinutes = 5;
    public int blackoutKills = 15;
    public int blackoutMinutes = 5;
    /** How long the thermal scope runs, and how long an empty one takes to recharge while lowered. */
    public int scopeSeconds = 7;
    public int scopeRechargeSeconds = 5;
    public int flareSeconds = 8;
    public int gunGameGuns = 20;
    public int gunGameMaxSpecials = 2;
    public int gunGameMinutes = 15;
    public int duelRoundsToWin = 3;
    public int duelRoundSeconds = 90;
    public float duelGadgetChance = 0.4f;
    /** Chests placed per match, out of all the map's loot spots. */
    public int brChests = 40;
    /** Storm stages in order. A comeback is possible until the last one starts, and so are supply drops. */
    public List<StormStage> brStorm = List.of(new StormStage(110, 45, 75, 1), new StormStage(55, 40, 42, 1.5f), new StormStage(45, 35, 20, 2.5f),
            new StormStage(30, 25, 8, 4), new StormStage(20, 35, 0, 6));
    /** The chance of a comeback at the start of a match, falling steadily to the second one as the last storm stage starts. */
    public float comebackEarly = 0.8f;
    public float comebackLate = 0.2f;
    public int supplyFirstSeconds = 75;
    public int supplyEverySeconds = 90;
    public float attachmentChance = 0.5f;
    public List<String> bannedGuns = List.of();
    public List<String> bannedAttachments = List.of("tacz:ammo_mod_he");
    /** Gun id to tier 1 (weakest) through 5; overrides the computed tier. */
    public Map<String, Integer> tierOverrides = Map.of();

    /** The storm waits, then shrinks to this radius in blocks. */
    public record StormStage(int waitSeconds, int shrinkSeconds, double radius, float damagePerSecond) { }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Tuning read(String json) {
        JsonObject saved = GSON.fromJson(json, JsonObject.class);
        int from = saved.has("version") ? saved.get("version").getAsInt() : 2;
        OLD_DEFAULTS.forEach((version, defaults) -> {
            if (version > from) defaults.forEach((key, old) -> { if (saved.has(key) && saved.get(key).getAsDouble() == old) saved.remove(key); });
        });
        saved.addProperty("version", VERSION);
        return GSON.fromJson(saved, Tuning.class);
    }

    public static Tuning load() {
        Path file = FMLPaths.CONFIGDIR.get().resolve("gungames.json");
        try {
            Tuning t = Files.exists(file) ? read(Files.readString(file)) : new Tuning();
            Files.writeString(file, GSON.toJson(t));
            return t;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
