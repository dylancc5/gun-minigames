package games.gungames.dev;

import com.mojang.logging.LogUtils;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod("gungamesdev")
public final class HarnessMod {
    private Mailbox box;

    public HarnessMod(Dist dist) {
        if (dist == Dist.CLIENT) {
            ClientHarness.install();
        }
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> MapCheck.register(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(net.minecraft.commands.Commands.literal("cansee")
                .then(net.minecraft.commands.Commands.argument("a", net.minecraft.commands.arguments.EntityArgument.player()).then(net.minecraft.commands.Commands.argument("b", net.minecraft.commands.arguments.EntityArgument.player()).executes(c -> {
                    boolean sees = net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "a").hasLineOfSight(net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "b"));
                    c.getSource().sendSuccess(() -> Component.literal(sees ? "yes" : "no"), false);
                    return 1;
                })))));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(net.minecraft.commands.Commands.literal("rangeday")
                .then(net.minecraft.commands.Commands.argument("day", com.mojang.brigadier.arguments.LongArgumentType.longArg()).executes(c -> {
                    games.gungames.range.Range.pretend(java.time.LocalDate.ofEpochDay(com.mojang.brigadier.arguments.LongArgumentType.getLong(c, "day")));
                    return 1;
                }))));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) -> {
            if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p) LogUtils.getLogger().info("HURT {} {} by {} at {}", p.getScoreboardName(), e.getNewDamage(), e.getSource().getMsgId(), p.blockPosition().toShortString());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ExplosionEvent.Start e) -> {
            if (!e.getLevel().isClientSide()) LogUtils.getLogger().info("BLAST {} {}", e.getExplosion().center().x, e.getExplosion().center().z);
        });
        NeoForge.EVENT_BUS.addListener((com.tacz.guns.api.event.common.EntityHurtByGunEvent.Pre e) -> {
            if (e.getLogicalSide().isServer()) LogUtils.getLogger().info("GUNHIT {} {}", e.getGunId(), e.isHeadShot() ? "head" : "body");
        });
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> {
            e.getServer().setUsesAuthentication(false);
            box = new Mailbox(dist == Dist.CLIENT
                    ? e.getServer().getServerDirectory().resolve("integrated").toAbsolutePath()
                    : e.getServer().getServerDirectory().toAbsolutePath());
            LogUtils.getLogger().info("HARNESS server ready");
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (box == null) return;
            for (String line : box.poll()) {
                String[] p = line.split("\t", 2);
                box.reply(p[0], run(e.getServer(), p[1]));
            }
        });
    }

    private static String run(MinecraftServer server, String command) {
        StringBuilder sb = new StringBuilder();
        CommandSource sink = new CommandSource() {
            @Override public void sendSystemMessage(Component c) { sb.append(c.getString()).append('\n'); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        CommandSourceStack src = server.createCommandSourceStack().withSource(sink);
        server.getCommands().performPrefixedCommand(src, command);
        return sb.toString();
    }
}
