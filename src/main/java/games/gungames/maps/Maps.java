package games.gungames.maps;

import games.gungames.GunGames;
import games.gungames.core.Arena;
import games.gungames.core.Mode;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.List;
import java.util.stream.Stream;

public final class Maps {
    public static final int VOID_Y = 20;
    public static final LobbyMap LOBBY = new LobbyMap();
    public static final RangeMap RANGE = new RangeMap();
    /** The deathmatches and gun game vote between these. */
    private static final List<GameMap> SHARED = List.of(new LongStreet(), new Midtown(), new CloseQuarters(), new DesertCanyon(), new SnowyValley(), new Airfield(), new RiceTerraces());
    private static final GameMap BLACKOUT = new BlackoutHall();
    /** Duels run in any free one of these. */
    private static final List<GameMap> DUEL = List.of(new DuelRooftop(), new DuelYard(), new DuelDesert(), new DuelSnow());
    public static final BattleRoyaleMap BATTLE_ROYALE = new IslandMap();

    public static Stream<GameMap> all() { return Stream.of(Stream.of(LOBBY, RANGE), SHARED.stream(), DUEL.stream(), Stream.of(BLACKOUT, BATTLE_ROYALE)).flatMap(s -> s); }

    public static List<Arena> arenasFor(Mode mode) {
        return switch (mode) {
            case TEAM_DEATHMATCH, FREE_FOR_ALL, GUN_GAME, KING_OF_THE_HILL, ONE_IN_THE_CHAMBER, KILL_CONFIRM -> SHARED.stream().map(GameMap::arena).toList();
            case BLACKOUT -> List.of(BLACKOUT.arena());
            case CHALLENGE -> DUEL.stream().map(GameMap::arena).toList();
            case BATTLE_ROYALE -> List.of(BATTLE_ROYALE.arena());
        };
    }

    /** Builds every map whose version is newer than what the world holds. */
    public static void buildMissing(ServerLevel level) {
        level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, level.getServer());
        Built built = level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Built::new, Built::read), "gungames_maps");
        all().filter(m -> built.versions.getInt(m.arena().id()) != m.version()).forEach(m -> {
            run(level, m);
            built.versions.putInt(m.arena().id(), m.version());
            built.setDirty();
        });
        BATTLE_ROYALE.lootSpots();
    }

    public static boolean build(ServerLevel level, String id) {
        return all().filter(m -> m.arena().id().equals(id)).peek(m -> run(level, m)).count() > 0;
    }

    private static void run(ServerLevel level, GameMap m) {
        long t = System.currentTimeMillis();
        Brush b = new Brush();
        m.build(b);
        b.flush(level);
        GunGames.LOG.info("Built map {} in {} ms", m.arena().id(), System.currentTimeMillis() - t);
    }

    private static final class Built extends SavedData {
        private CompoundTag versions = new CompoundTag();

        static Built read(CompoundTag tag, HolderLookup.Provider p) {
            Built b = new Built();
            b.versions = tag.getCompound("versions");
            return b;
        }

        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider p) {
            tag.put("versions", versions);
            return tag;
        }
    }
}
