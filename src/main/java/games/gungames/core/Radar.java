package games.gungames.core;

import games.gungames.GunGames;
import games.gungames.maps.Maps;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** What each player's minimap may show. Clients draw only what is sent here, so a hidden player never leaves the server. */
public final class Radar {
    public enum Kind { MATE, ENEMY, SUPPLY, CAMP, HILL }
    public record Blip(Kind kind, float x, float z) { }
    public record Ring(float x, float z, float radius) { }
    /** Things on the map that aren't players. */
    public record Marks(@Nullable Ring storm, @Nullable Ring next, List<Blip> blips) {
        public static final Marks NONE = new Marks(null, null, List.of());
    }

    /** The whole arena from above, one packed map color per block. */
    record Picture(int minX, int minZ, int width, byte[] colors) { }

    private static final int EVERY = 2, GLASS_DEPTH = 24;

    private final Map<String, Picture> pictures = new HashMap<>();
    private final Map<UUID, String> sent = new HashMap<>();

    Radar(ServerLevel level) {
        long t = System.currentTimeMillis();
        Maps.all().filter(m -> m != Maps.LOBBY && m != Maps.RANGE).forEach(m -> pictures.put(m.arena().id(), draw(level, m.arena().bounds())));
        GunGames.LOG.info("Drew the minimaps in {} ms", System.currentTimeMillis() - t);
    }

    void tick(long tick, Iterable<Match> matches) {
        if (tick % EVERY != 0) return;
        for (Match m : matches) for (ServerPlayer p : m.players()) {
            String arena = m.setup().arena().id();
            if (!arena.equals(sent.put(p.getUUID(), arena))) {
                Picture pic = pictures.get(arena);
                PacketDistributor.sendToPlayer(p, new Net.MapPicture(pic.minX, pic.minZ, pic.width, pic.colors));
            }
            PacketDistributor.sendToPlayer(p, new Net.Blips(m.marks(), m.playersSeenBy(p)));
        }
    }

    void forget(ServerPlayer p) { sent.remove(p.getUUID()); }

    private static Picture draw(ServerLevel level, AABB area) {
        int minX = (int) area.minX, minZ = (int) area.minZ, width = (int) area.getXsize(), depth = (int) area.getZsize();
        byte[] colors = new byte[width * depth];
        for (int x = 0; x < width; x++) {
            int before = Integer.MIN_VALUE;
            for (int z = 0; z < depth; z++) {
                int top = level.getChunk(minX + x >> 4, minZ + z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING, minX + x, minZ + z);
                Column c = column(level, minX + x, top, minZ + z, GLASS_DEPTH);
                colors[z * width + x] = c.shade(before);
                before = c.y;
            }
        }
        return new Picture(minX, minZ, width, colors);
    }

    /** The first colored block below a point. */
    public record Column(MapColor color, int y) {
        /** Slopes facing north are lighter, as on a vanilla map. */
        public byte shade(int northY) {
            if (northY == Integer.MIN_VALUE || color == MapColor.WATER || y == northY) return color.getPackedId(MapColor.Brightness.NORMAL);
            return color.getPackedId(y > northY ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW);
        }
    }

    public static Column column(BlockGetter level, int x, int fromY, int z, int depth) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, fromY, z);
        for (int y = fromY; y >= fromY - depth; y--) {
            MapColor c = level.getBlockState(at.setY(y)).getMapColor(level, at);
            if (c != MapColor.NONE) return new Column(c, y);
        }
        return new Column(MapColor.NONE, fromY - depth);
    }

    public static List<Blip> join(List<Blip> a, List<Blip> b) {
        List<Blip> out = new ArrayList<>(a);
        out.addAll(b);
        return out;
    }
}
