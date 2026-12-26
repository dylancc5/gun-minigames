package games.gungames.dev;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

final class Mailbox {
    private final Path in;
    private final Path out;
    private int consumed;

    Mailbox(Path dir) {
        in = dir.resolve("harness.in");
        out = dir.resolve("harness.out");
        try {
            Files.writeString(in, "");
            Files.writeString(out, "");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    List<String> poll() {
        try {
            String text = Files.readString(in);
            int end = text.lastIndexOf('\n');
            if (end < 0) return List.of();
            List<String> lines = text.substring(0, end).lines().toList();
            List<String> fresh = List.copyOf(lines.subList(Math.min(consumed, lines.size()), lines.size()));
            consumed = lines.size();
            return fresh;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    void reply(String id, String body) {
        try {
            Files.writeString(out, id + "\t" + body.replace("\n", "\\n") + "\n", StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
