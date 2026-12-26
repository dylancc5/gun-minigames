package games.gungames.range;

import games.gungames.maps.Board;
import games.gungames.maps.LobbyMap;
import games.gungames.maps.RangeMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Writes the high scores on the walls. A board is three signs, one above the other: a title, then five scores. */
final class Scoreboards {
    private static final int ROWS = 5, HEADING = 4, SIGNS = 3;

    static void post(ServerLevel level, HighScores scores, Component gun) {
        List<String> today = board("TODAY", gun.getString(), scores.today()), ever = board("ALL TIME", "", scores.ever());
        Stream.of(LobbyMap.TODAY, RangeMap.TODAY).forEach(p -> Board.write(level, p, SIGNS, today));
        Stream.of(LobbyMap.ALL_TIME, RangeMap.ALL_TIME).forEach(p -> Board.write(level, p, SIGNS, ever));
    }

    private static List<String> board(String title, String detail, List<HighScores.Entry> scores) {
        List<String> out = new ArrayList<>(List.of(title));
        List<String> about = Board.wrap(detail);
        out.addAll(about.subList(0, Math.min(about.size(), HEADING - 1)));
        while (out.size() < HEADING) out.add("");
        for (int i = 0; i < Math.min(ROWS, scores.size()); i++) out.add(row(i + 1, scores.get(i)));
        return out;
    }

    private static String row(int place, HighScores.Entry e) {
        String points = " " + e.points();
        return place + " " + e.name().substring(0, Math.min(e.name().length(), Board.WIDTH - 2 - points.length())) + points;
    }
}
