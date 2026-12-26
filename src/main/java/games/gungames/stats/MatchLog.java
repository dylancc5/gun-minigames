package games.gungames.stats;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import games.gungames.GunGames;
import games.gungames.core.Kill;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** One JSON-lines file per match in gungames-logs: a "match" line, one line per event, per-gun totals, then "result". */
public final class MatchLog {
    private static final class GunTotals {
        int offered, shots, hits, kills;
        float damage;
    }

    private static final Gson GSON = new Gson();
    private final List<String> lines = new ArrayList<>();
    private final Map<String, GunTotals> guns = new TreeMap<>();
    private final String name;

    public MatchLog(String mode) {
        name = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS")) + "_" + mode;
    }

    public void event(String type, long tick, Map<String, ?> fields) {
        JsonObject o = new JsonObject();
        o.addProperty("event", type);
        o.addProperty("tick", tick);
        fields.forEach((k, v) -> o.add(k, GSON.toJsonTree(v)));
        lines.add(o.toString());
        GunGames.LOG.debug("{}", o);
    }

    public void kill(long tick, Kill k, long victimAliveTicks, long fightTicks) {
        Map<String, Object> f = new TreeMap<>();
        f.put("victim", k.victim().getScoreboardName());
        f.put("killer", k.killer() == null ? "" : k.killer().getScoreboardName());
        f.put("kind", k.kind());
        f.put("cause", k.cause());
        f.put("weapon", k.weapon());
        f.put("attachments", k.attachments());
        f.put("distance", Math.round(k.distance() * 10) / 10.0);
        f.put("headshot", k.headshot());
        f.put("victimArmor", k.victim().getArmorValue());
        f.put("victimAliveTicks", victimAliveTicks);
        f.put("fightTicks", fightTicks);
        f.put("victimPos", at(k.victim().position()));
        if (k.killer() != null) f.put("killerPos", at(k.killer().position()));
        event("kill", tick, f);
        if (!k.weapon().isEmpty()) totals(k.weapon()).kills++;
    }

    public void offered(String gun) { totals(gun).offered++; }
    public void shot(String gun) { totals(gun).shots++; }

    public void hit(String gun) { totals(gun).hits++; }
    public void damage(String gun, float amount) { totals(gun).damage += amount; }

    public void finish(long tick, List<ServerPlayer> winners, String reason) {
        guns.forEach((id, t) -> event("gun", tick, Map.of("gun", id, "offered", t.offered, "shots", t.shots,
                "hits", t.hits, "kills", t.kills, "damage", t.damage)));
        event("result", tick, Map.of("winners", winners.stream().map(ServerPlayer::getScoreboardName).toList(),
                "reason", reason, "seconds", tick / 20));
        Path dir = FMLPaths.GAMEDIR.get().resolve("gungames-logs");
        try {
            Files.createDirectories(dir);
            Files.write(dir.resolve(name + ".jsonl"), lines);
        } catch (IOException e) {
            GunGames.LOG.error("Could not write match log {}", name, e);
        }
    }

    private GunTotals totals(String gun) { return guns.computeIfAbsent(gun, g -> new GunTotals()); }

    private static List<Integer> at(Vec3 v) { return List.of((int) Math.floor(v.x), (int) Math.floor(v.y), (int) Math.floor(v.z)); }
}
