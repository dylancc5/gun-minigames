package games.gungames.modes.br;

import games.gungames.core.Net;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Collection;

/** The comeback slot machine: three reels stop one by one. Three stars means you drop back in. */
public final class Reels {
    public static final int START = 35, DONE = 110;
    private static final int[] STOPS = {55, 70, 90};
    private static final int FRAME = 3;

    /** Called every tick with ticks since death. Watchers see the reels small, above the hotbar. */
    public static void show(ServerPlayer p, Collection<ServerPlayer> watchers, int t, boolean win) {
        if (t < START || t % FRAME != 0) return;
        MutableComponent row = Component.empty();
        for (int i = 0; i < STOPS.length; i++) row.append(symbol(i, t, win)).append(i < STOPS.length - 1 ? "  " : "");
        PacketDistributor.sendToPlayer(p, new Net.Banner(row, Component.literal("Comeback roll").withStyle(ChatFormatting.GRAY), 15));
        Component small = Component.literal(p.getScoreboardName() + "  ").withStyle(ChatFormatting.GRAY).append(row);
        for (ServerPlayer w : watchers) if (w != p) w.displayClientMessage(small, true);
        if (t < STOPS[2]) p.playNotifySound(SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.MASTER, 0.7f, 1.4f);
        for (int stop : STOPS) if (t - stop >= 0 && t - stop < FRAME) p.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.MASTER, 1, 1);
    }

    /** A loss always comes down to the last reel. */
    private static Component symbol(int reel, int t, boolean win) {
        boolean stopped = t >= STOPS[reel];
        boolean star = stopped ? win || reel < 2 : (t / FRAME + reel) % 2 == 0;
        return star ? Component.literal("★").withStyle(ChatFormatting.GOLD) : Component.literal("☠").withStyle(ChatFormatting.RED);
    }
}
