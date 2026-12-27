package games.gungames.core;

import games.gungames.GunGames;
import games.gungames.maps.Board;
import games.gungames.maps.LobbyMap;
import net.minecraft.server.level.ServerLevel;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/** The latest changes, on a board in the lobby: a title sign, and below it one sign per change. news.txt has one change per line; the release command writes it. */
public final class News {
    public static final int CHANGES = 3;
    private static final String FILE = "/gungames/news.txt";

    static void post(ServerLevel level) {
        Board.write(level, LobbyMap.NEWS, 1, List.of("", "WHAT'S NEW", GunGames.version()));
        List<String> changes = changes();
        for (int i = 0; i < CHANGES; i++) Board.write(level, LobbyMap.NEWS.offset(1 - i, -1, 0), 1, i < changes.size() ? Board.wrap(changes.get(i)) : List.of());
    }

    public static List<String> changes() {
        try (InputStream in = Objects.requireNonNull(News.class.getResourceAsStream(FILE), FILE)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> !l.isBlank()).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
