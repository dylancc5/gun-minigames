package games.gungames.modes.br;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.Objective;
import xiao.battleroyale.BattleRoyale;
import xiao.battleroyale.api.event.CustomEventType;
import xiao.battleroyale.api.event.ICustomEvent;
import xiao.battleroyale.api.event.ICustomEventHandler;
import xiao.battleroyale.api.game.IGameManager;
import xiao.battleroyale.config.AbstractConfigSubManager;
import xiao.battleroyale.config.common.game.gamerule.GameruleConfigManager;
import xiao.battleroyale.config.common.game.spawn.SpawnConfigManager;
import xiao.battleroyale.config.common.game.stats.StatsConfigManager;
import xiao.battleroyale.config.common.game.zone.ZoneConfigManager;
import xiao.battleroyale.util.ChatUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Runs Custom BattleRoyale for its zone, wall and storm damage only. Deaths, teleports, loot and the winner stay with our match. */
public final class Storm {
    private static final String FILE = "gungames";
    /** CBR keeps this up to date even with its scoreboards turned off. */
    private static final String CBR_SCORES = "cbr_gameInfo";
    private static final int FOREVER = 20 * 60 * 60, BOTTOM = -64, HEIGHT = 384;
    private static final Set<CustomEventType> OURS = Set.of(CustomEventType.GAME_PLAYER_DOWN_EVENT, CustomEventType.GAME_PLAYER_DEATH_EVENT,
            CustomEventType.GAME_COMPLETE_EVENT, CustomEventType.GAME_LOBBY_TELEPORT_EVENT, CustomEventType.GAME_LOOT_EVENT);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static boolean listening, running;

    /** False if CBR refused to start. */
    public static boolean start(ServerLevel level, StormPlan plan, Collection<ServerPlayer> players) {
        listen();
        IGameManager game = BattleRoyale.getGameManager();
        if (game.isInGame()) game.stopGame(level);
        boolean selected = select(ZoneConfigManager.get(), zones(plan)) & select(GameruleConfigManager.get(), rules()) & select(SpawnConfigManager.get(), spawns())
                & select(StatsConfigManager.get(), stats());
        if (!selected) return false;
        game.initGame(level);
        int team = 1;
        for (ServerPlayer p : players) if (!game.getTeamManager().addToTeam(null, p, team++)) return false;
        running = game.startGame(level);
        return running;
    }

    public static boolean isRunning() { return running && BattleRoyale.getGameManager().isInGame(); }

    /** Without this CBR would keep hurting a player who left our match and logged back in. */
    public static void release(ServerPlayer p) {
        var teams = BattleRoyale.getGameManager().getTeamManager();
        var known = teams.getGamePlayerByUUID(p.getUUID());
        if (isRunning() && known != null) teams.forceEliminatePlayerSilence(known);
    }

    public static void stop(ServerLevel level) {
        if (isRunning()) BattleRoyale.getGameManager().stopGame(level);
        running = false;
        Objective info = level.getScoreboard().getObjective(CBR_SCORES);
        if (info != null) level.getScoreboard().removeObjective(info);
    }

    private static void listen() {
        if (listening) return;
        listening = true;
        ChatUtils.setToAll(false);
        ChatUtils.setToPlayer(false);
        ICustomEventHandler keepOut = new ICustomEventHandler() {
            @Override public String getEventHandlerName() { return "gungames:storm"; }
            @Override public void handleEvent(CustomEventType type, ICustomEvent e) { if (running) e.setCanceled(true); }
        };
        OURS.forEach(type -> BattleRoyale.getEventRegister().register(keepOut, type));
    }

    private static boolean select(AbstractConfigSubManager<?> manager, List<?> entries) {
        Path dir = manager.getConfigDirPath();
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(FILE + ".json"), GSON.toJson(entries));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return manager.reloadConfigs() && manager.switchConfigFile(FILE);
    }

    private static List<?> zones(StormPlan plan) {
        List<Object> out = new ArrayList<>();
        for (StormPlan.Stage s : plan.stages()) {
            boolean last = s == plan.stages().getLast();
            out.add(Map.of("zoneId", out.size(), "zoneName", "Storm", "zoneColor", "#8A5CFF48",
                    "zoneDelay", s.start(), "zoneTime", last ? FOREVER : s.hold() + s.shrink(),
                    "zoneFunc", Map.of("zoneFuncType", "safe", "moveDelay", s.hold(), "moveTime", s.shrink(),
                            "tickFrequency", 20, "tickOffset", 0, "damage", s.damage()),
                    "zoneShape", Map.of("zoneShapeType", "circle", "start", shape(s.from()), "end", shape(s.to()), "allowBadShape", false)));
        }
        return out;
    }

    private static Map<?, ?> shape(StormPlan.Circle c) {
        return Map.of(
                "center", Map.of("centerType", "fixed", "fixed", vec(c.x(), BOTTOM, c.z()), "randomRange", 0, "playerCenterLerp", 0),
                "dimension", Map.of("dimensionType", "fixed", "fixed", vec(c.radius(), HEIGHT, c.radius()), "randomRange", 0),
                "rotation", Map.of("rotationType", "fixed", "fixed", 0, "randomRange", 0));
    }

    private static List<?> rules() {
        return List.of(Map.of("gameId", 0, "default", true, "gameName", "Gun Minigames", "color", "#FFFFFFAA",
                "battleroyale", Map.ofEntries(Map.entry("defaultLevelKey", "minecraft:overworld"), Map.entry("playerTotal", 100), Map.entry("teamSize", 1),
                        Map.entry("aiTeammate", false), Map.entry("aiEnemy", false), Map.entry("requiredTeamToStart", 1), Map.entry("winnerTeamTotal", 1),
                        Map.entry("maxGameTime", FOREVER), Map.entry("lobbyCenter", vec(0, 64, 0)), Map.entry("lobbyDimension", vec(1, 1, 1)),
                        Map.entry("lobbyMuteki", false), Map.entry("lobbyHeal", false), Map.entry("lobbyChangeGamemode", false),
                        Map.entry("lobbyTeleportDropInventory", false), Map.entry("lobbyTeleportClearInventory", false),
                        Map.entry("recordGameStats", false), Map.entry("autoJoinGame", false)),
                "minecraft", Map.ofEntries(Map.entry("adventureMode", true), Map.entry("mobGriefing", false), Map.entry("autoSaturation", false),
                        Map.entry("naturalRegeneration", false), Map.entry("doMobSpawning", false), Map.entry("doFireTick", false), Map.entry("doDaylightCycle", false),
                        Map.entry("doWeatherCycle", false), Map.entry("fallDamage", true), Map.entry("clearInventoryAtStart", false),
                        Map.entry("showDeathMessages", false), Map.entry("keepInventory", false), Map.entry("doImmediateRespawn", true), Map.entry("doTimeSet", false)),
                "game", Map.ofEntries(Map.entry("teleportWhenInitGame", false), Map.entry("buildVanillaTeam", false), Map.entry("healAllAtStart", false),
                        Map.entry("friendlyFire", true), Map.entry("canHurtNonGamePlayer", true), Map.entry("allowInterfererDamage", true), Map.entry("removeInvalidTeam", false), Map.entry("maxPlayerInvalidTime", FOREVER),
                        Map.entry("teleportInterfererToLobby", false), Map.entry("forceEliminationTeleportToLobby", false), Map.entry("keepTeamAfterGame", false),
                        Map.entry("teleportAfterGame", true), Map.entry("teleportWinnerAfterGame", true),
                        Map.entry("initGameAfterGame", false), Map.entry("restartAfterGame", false)),
                "extraRule", Map.of("protocol", "", "jsonTag", Map.of())));
    }

    /** CBR requires a spawner; this one is already past its time limit, so it never teleports anyone. */
    private static List<?> spawns() {
        return List.of(Map.of("id", 0, "name", "None", "color", "#FFFFFFAA", "preZoneCenterOffset", 0,
                "entry", Map.of("spawnType", "teleport", "spawnShapeType", "circle", "center", vec(0, 64, 0), "dimension", vec(1, 0, 1),
                        "detailType", "fixed", "fixedPos", List.of(vec(0, 64, 0)), "hangTime", -1, "teamTogether", false, "findGround", false, "randomRange", 0)));
    }

    private static List<?> stats() {
        return List.of(Map.of("id", 0, "name", "None", "color", "#FFFFFFAA", "scoreboard", Map.of("recordScoreboard", false)));
    }

    private static String vec(double x, double y, double z) { return x + "," + y + "," + z; }
}
