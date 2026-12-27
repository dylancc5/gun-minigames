package games.gungames.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import games.gungames.GunGames;
import games.gungames.core.Net;
import games.gungames.core.Radar;
import games.gungames.core.Radar.Blip;
import games.gungames.core.Radar.Ring;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.List;

/** The round map in the corner and the whole-arena map on a held key. Knows only what the server sent about players. */
public final class Minimap {
    /** Sizes as shares of the window height. */
    private static final float DIAMETER = 0.24f, MARGIN = 0.02f, FULL = 0.74f, DOT = 0.0065f, LINE = 0.003f;
    /** Blocks from the middle of the round map to its edge, and blocks scanned around the player. */
    private static final int VIEW = 40, SCAN = 52, SIZE = SCAN * 2;
    private static final int RESCAN_TICKS = 5, LIFETIME = 40, CORNERS = 64, ROOF = 24, FLOOR = 16;
    private static final int MATE = 0xFF4FC3F7, ENEMY = 0xFFFF3B30, SUPPLY = 0xFFFFC107, CAMP = 0xFFFF7A2F, HILL = 0xFFFFFFFF, SELF = 0xFFFFFFFF, STORM = 0xFFC06CFF, NEXT = 0xFFFFFFFF;
    private static final int EDGE = 0xFF101018, BACK = 0xC0101018, VOID = 0xFF181818;

    private static @Nullable Net.Blips data;
    private static int age;
    private static @Nullable DynamicTexture near, whole;
    private static @Nullable Net.MapPicture picture;
    private static int originX, originZ;
    private static boolean indoors;
    private static long scanMicros;

    public static void receive(Net.Blips blips) {
        data = blips;
        age = 0;
    }

    public static void receive(Net.MapPicture p) {
        int depth = p.colors().length / p.width();
        if (whole != null) whole.close();
        whole = new DynamicTexture(p.width(), depth, false);
        for (int i = 0; i < p.colors().length; i++) whole.getPixels().setPixelRGBA(i % p.width(), i / p.width(), color(p.colors()[i]));
        whole.upload();
        picture = p;
    }

    static void clear() { data = null; }

    /** For the test harness: what is known about players and where the map is centered. */
    public static String describe() {
        if (data == null || Darkness.isOn()) return "off";
        StringBuilder out = new StringBuilder((indoors ? "indoors" : "outdoors") + "|" + (Keys.MAP.isDown() ? "full" : "round") + "|" + (data.marks().storm() == null ? "" : "storm") + "|");
        for (Blip b : blips()) out.append(b.kind()).append(' ').append(Math.round(b.x())).append(' ').append(Math.round(b.z())).append(';');
        return out.append('|').append(scanMicros).toString();
    }

    private static int color(byte packed) {
        int c = MapColor.getColorFromPackedId(packed & 0xFF);
        return c >>> 24 == 0 ? VOID : c;
    }

    private static Entity subject(Minecraft mc) { return Replay.isPlaying() ? Replay.killer() : mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity(); }

    /** A replay shows its own two players; live positions would point at people who have moved on. */
    private static List<Blip> blips() {
        if (!Replay.isPlaying()) return Radar.join(data.marks().blips(), data.players());
        Entity v = Replay.victim();
        return List.of(new Blip(Radar.Kind.ENEMY, (float) v.getX(), (float) v.getZ()));
    }

    static void tick(Minecraft mc) {
        if (data == null) return;
        if (++age > LIFETIME || mc.level == null) {
            clear();
            return;
        }
        if (mc.level.getGameTime() % RESCAN_TICKS == 0) scan(mc.level, subject(mc));
    }

    private static void scan(ClientLevel level, Entity e) {
        if (near == null) near = new DynamicTexture(SIZE, SIZE, false);
        long t = System.nanoTime();
        originX = e.getBlockX() - SCAN;
        originZ = e.getBlockZ() - SCAN;
        int eye = Mth.floor(e.getEyeY());
        indoors = isRoofed(level, e, eye);
        NativeImage image = near.getPixels();
        for (int x = 0; x < SIZE; x++) {
            int before = Integer.MIN_VALUE;
            for (int z = 0; z < SIZE; z++) {
                int wx = originX + x, wz = originZ + z;
                int from = indoors ? eye : level.getHeight(Heightmap.Types.MOTION_BLOCKING, wx, wz);
                Radar.Column c = Radar.column(level, wx, from, wz, indoors ? FLOOR : ROOF);
                boolean wall = indoors && c.y() == eye;
                image.setPixelRGBA(x, z, color(wall ? c.color().getPackedId(MapColor.Brightness.LOWEST) : c.shade(before)));
                before = c.y();
            }
        }
        near.upload();
        scanMicros = (System.nanoTime() - t) / 1000;
    }

    private static boolean isRoofed(ClientLevel level, Entity e, int eye) {
        var at = e.blockPosition().mutable();
        for (int y = eye + 1; y <= eye + ROOF; y++) {
            var state = level.getBlockState(at.setY(y));
            if (state.getMapColor(level, at) != MapColor.NONE && !state.is(BlockTags.LEAVES)) return true;
        }
        return false;
    }

    static void draw(GuiGraphics g, DeltaTracker time) {
        Minecraft mc = Minecraft.getInstance();
        if (data == null || near == null || mc.options.hideGui || Darkness.isOn() || mc.getDebugOverlay().showDebugScreen()) return;
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        Entity e = subject(mc);
        float partial = time.getGameTimeDeltaPartialTick(false);
        Vec3 at = e.getPosition(partial);
        float yaw = e.getViewYRot(partial) * Mth.DEG_TO_RAD;
        if (Keys.MAP.isDown() && whole != null) drawWhole(g, at, yaw);
        else drawRound(g, at, yaw);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    /** Turns world positions into screen positions. @param clip radius nothing is drawn beyond, or 0 */
    private record View(Matrix4f pose, float cx, float cy, float scale, double x, double z, float sin, float cos, float clip) {
        /** To the right and downward on the screen. */
        float sx(double wx, double wz) { return cx + scale * (float) (-(wx - x) * cos - (wz - z) * sin); }
        float sy(double wx, double wz) { return cy + scale * (float) ((wx - x) * sin - (wz - z) * cos); }
    }

    private static void drawRound(GuiGraphics g, Vec3 at, float yaw) {
        float r = g.guiHeight() * DIAMETER / 2, c = r + g.guiHeight() * MARGIN, border = Math.max(1, g.guiHeight() * LINE);
        Matrix4f pose = g.pose().last().pose();
        View v = new View(pose, c, c, r / VIEW, at.x, at.z, Mth.sin(yaw), Mth.cos(yaw), r);
        disc(pose, c, c, r + border, EDGE);
        BufferBuilder b = textured(near.getId(), VertexFormat.Mode.TRIANGLE_FAN);
        for (int i = -1; i <= CORNERS; i++) {
            float a = Mth.TWO_PI * i / CORNERS, dx = i < 0 ? 0 : Mth.cos(a), dy = i < 0 ? 0 : Mth.sin(a);
            double wx = at.x + VIEW * (-dx * v.cos + dy * v.sin), wz = at.z + VIEW * (-dx * v.sin - dy * v.cos);
            b.addVertex(pose, c + dx * r, c + dy * r, 0).setUv((float) (wx - originX) / SIZE, (float) (wz - originZ) / SIZE);
        }
        draw(b);
        marks(g, v);
        arrow(pose, c, c, g.guiHeight() * DOT * 1.6f, 0, SELF, EDGE);
    }

    private static void drawWhole(GuiGraphics g, Vec3 at, float yaw) {
        int depth = picture.colors().length / picture.width();
        float scale = g.guiHeight() * FULL / Math.max(picture.width(), depth), w = picture.width() * scale, h = depth * scale;
        float left = (g.guiWidth() - w) / 2, top = (g.guiHeight() - h) / 2;
        g.fill((int) left - 3, (int) top - 3, (int) (left + w) + 3, (int) (top + h) + 3, BACK);
        g.flush();
        Matrix4f pose = g.pose().last().pose();
        BufferBuilder b = textured(whole.getId(), VertexFormat.Mode.QUADS);
        b.addVertex(pose, left, top, 0).setUv(0, 0);
        b.addVertex(pose, left, top + h, 0).setUv(0, 1);
        b.addVertex(pose, left + w, top + h, 0).setUv(1, 1);
        b.addVertex(pose, left + w, top, 0).setUv(1, 0);
        draw(b);
        View v = new View(pose, left, top, scale, picture.minX(), picture.minZ(), 0, -1, 0);
        g.enableScissor((int) left, (int) top, (int) (left + w), (int) (top + h));
        marks(g, v);
        g.disableScissor();
        arrow(pose, v.sx(at.x, at.z), v.sy(at.x, at.z), g.guiHeight() * DOT * 1.6f, yaw + Mth.PI, SELF, EDGE);
    }

    private static void marks(GuiGraphics g, View v) {
        float line = Math.max(0.5f, g.guiHeight() * LINE), dot = g.guiHeight() * DOT;
        ring(v, data.marks().next(), NEXT, line * 0.7f);
        ring(v, data.marks().storm(), STORM, line);
        for (Blip b : blips()) {
            float x = v.sx(b.x(), b.z()), y = v.sy(b.x(), b.z());
            float off = (float) Math.hypot(x - v.cx, y - v.cy), reach = v.clip - dot;
            if (v.clip > 0 && off > reach) {
                if (b.kind() == Radar.Kind.ENEMY || b.kind() == Radar.Kind.CAMP) continue;
                x = v.cx + (x - v.cx) * reach / off;
                y = v.cy + (y - v.cy) * reach / off;
            }
            disc(v.pose, x, y, dot * 1.35f, EDGE);
            disc(v.pose, x, y, dot, switch (b.kind()) { case MATE -> MATE; case ENEMY -> ENEMY; case SUPPLY -> SUPPLY; case CAMP -> CAMP; case HILL -> HILL; });
        }
    }

    /** A circle's outline, leaving out whatever falls outside a round map. */
    private static void ring(View v, @Nullable Ring r, int color, float thickness) {
        if (r == null) return;
        int corners = Math.max(CORNERS, (int) (r.radius() * 3));
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float half = thickness / 2, scaled = r.radius() * v.scale, x = v.sx(r.x(), r.z()), y = v.sy(r.x(), r.z());
        for (int i = 0; i < corners; i++) {
            float a = Mth.TWO_PI * i / corners, z = Mth.TWO_PI * (i + 1) / corners;
            float ax = Mth.cos(a), ay = Mth.sin(a), zx = Mth.cos(z), zy = Mth.sin(z);
            if (v.clip > 0 && (Math.hypot(x + ax * scaled - v.cx, y + ay * scaled - v.cy) > v.clip || Math.hypot(x + zx * scaled - v.cx, y + zy * scaled - v.cy) > v.clip)) continue;
            b.addVertex(v.pose, x + ax * (scaled - half), y + ay * (scaled - half), 0).setColor(color);
            b.addVertex(v.pose, x + ax * (scaled + half), y + ay * (scaled + half), 0).setColor(color);
            b.addVertex(v.pose, x + zx * (scaled + half), y + zy * (scaled + half), 0).setColor(color);
            b.addVertex(v.pose, x + zx * (scaled - half), y + zy * (scaled - half), 0).setColor(color);
        }
        plain(b);
    }

    private static void disc(Matrix4f pose, float x, float y, float r, int color) {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        b.addVertex(pose, x, y, 0).setColor(color);
        for (int i = 0; i <= CORNERS; i++) b.addVertex(pose, x + r * Mth.cos(Mth.TWO_PI * i / CORNERS), y + r * Mth.sin(Mth.TWO_PI * i / CORNERS), 0).setColor(color);
        plain(b);
    }

    static void arrow(Matrix4f pose, float x, float y, float r, float turn, int color, int edge) {
        for (float size : new float[]{1.45f, 1}) {
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            for (float a : new float[]{0, 2.5f, -2.5f}) {
                b.addVertex(pose, x + r * size * Mth.sin(turn + a), y - r * size * Mth.cos(turn + a), 0).setColor(size > 1 ? edge : color);
            }
            plain(b);
        }
    }

    private static BufferBuilder textured(int texture, VertexFormat.Mode mode) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        return Tesselator.getInstance().begin(mode, DefaultVertexFormat.POSITION_TEX);
    }

    static void plain(BufferBuilder b) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        draw(b);
    }

    private static void draw(BufferBuilder b) {
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(GunGames.ID, "minimap");
}
