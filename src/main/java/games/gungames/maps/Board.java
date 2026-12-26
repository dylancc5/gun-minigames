package games.gungames.maps;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;

import java.util.ArrayList;
import java.util.List;

/** Text on signs, one above the other. */
public final class Board {
    /** Characters that fit a sign line, however wide the letters are. */
    public static final int WIDTH = 15;
    public static final int PER_SIGN = 4;

    public static List<String> wrap(String text) {
        List<String> lines = new ArrayList<>();
        for (String word : text.split(" ")) {
            if (!lines.isEmpty() && lines.getLast().length() + 1 + word.length() <= WIDTH) lines.set(lines.size() - 1, lines.getLast() + " " + word);
            else lines.add(word);
        }
        return lines;
    }

    /** @param top the uppermost sign */
    public static void write(ServerLevel level, BlockPos top, int signs, List<String> lines) {
        for (int s = 0; s < signs; s++) {
            if (!(level.getBlockEntity(top.below(s)) instanceof SignBlockEntity sign)) throw new IllegalStateException("no sign at " + top.below(s));
            SignText text = sign.getFrontText();
            for (int i = 0; i < PER_SIGN; i++) {
                int line = s * PER_SIGN + i;
                text = text.setMessage(i, Component.literal(line < lines.size() ? lines.get(line) : ""));
            }
            sign.setText(text, true);
        }
    }
}
