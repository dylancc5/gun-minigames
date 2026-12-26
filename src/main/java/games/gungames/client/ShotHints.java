package games.gungames.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import games.gungames.core.Net;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Bent marks near the edge of the screen that point to where shots came from: white for shots nearby, red for hits. One per shooter. */
public final class ShotHints {
    /** The oval the marks slide along, as shares of the window from its middle. */
    private static final float SIDE = 0.32f, TOP = 0.36f, BOTTOM = 0.32f;
    /** Room for the scoreboard and for the armor, hearts and hotbar, which grow with the GUI scale. */
    private static final int SCOREBOARD = 114, HOTBAR = 56;
    /** Rows of art pixels in the window. */
    private static final int ROWS = 270;
    private static final int FADE_OUT = 8;
    /** Shares of the window height. */
    private static final float BEND = 0.3f, THICK = 0.0085f, TIP = 0.0125f, TIP_WIDTH = 0.032f, ROUGH = 0.105f, EXACT = 0.078f, HIT_SIZE = 1.25f;
    /** How sharp the tip is, and how much the ends fade. */
    private static final float SHARP = 1.5f, SOFT_ENDS = 0.6f;
    private static final float WHITE_ALPHA = 0.6f, RED_ALPHA = 0.75f, EDGE_ALPHA = 0.36f;
    private static final int WHITE = 0xFFFFFF, RED = 0xFF4034, DARK = 0x101018;

    private static final class Shown {
        Net.ShotHint hint;
        int age;
        int left() { return hint.ticks() - age; }
    }

    private static final Map<Integer, Shown> shown = new LinkedHashMap<>();

    public static void receive(Net.ShotHint h) {
        if (h.ticks() == 0) {
            clear();
            return;
        }
        Shown s = shown.computeIfAbsent(h.shooter(), id -> new Shown());
        if (s.hint != null && s.hint.hit() && !h.hit()) return;
        s.hint = h;
        s.age = 0;
    }

    static void clear() { shown.clear(); }

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.player.isSpectator() || mc.player.isDeadOrDying() || FollowCamera.current().view() != Net.View.OFF) clear();
        shown.values().forEach(s -> s.age++);
        shown.values().removeIf(s -> s.left() <= 0);
    }

    /** For the test harness: shooter, color, degrees clockwise from straight ahead, strength, ticks left, and the point aimed at. */
    public static String describe() {
        Minecraft mc = Minecraft.getInstance();
        StringBuilder out = new StringBuilder();
        shown.forEach((id, s) -> out.append(String.format(Locale.ROOT, "%d %s %.1f %.2f %d %.2f %.2f;", id, s.hint.hit() ? "red" : "white",
                angle(s.hint, mc.player.position(), mc.player.getYRot()) * Mth.RAD_TO_DEG, s.hint.strength(), s.left(), s.hint.x(), s.hint.z())));
        return out.toString();
    }

    /** Clockwise from straight ahead. */
    private static float angle(Net.ShotHint h, Vec3 at, float yaw) {
        return Mth.wrapDegrees((float) (Math.atan2(h.z() - at.z, h.x() - at.x) * Mth.RAD_TO_DEG) - 90 - yaw) * Mth.DEG_TO_RAD;
    }

    static void draw(GuiGraphics g, DeltaTracker time) {
        Minecraft mc = Minecraft.getInstance();
        if (shown.isEmpty() || mc.player == null || mc.options.hideGui) return;
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        float partial = time.getGameTimeDeltaPartialTick(false);
        Vec3 at = mc.player.getPosition(partial);
        float yaw = mc.player.getViewYRot(partial);
        for (boolean hit : new boolean[]{false, true}) for (Shown s : shown.values()) {
            if (s.hint.hit() == hit) draw(g, s, angle(s.hint, at, yaw), Mth.clamp((s.left() - partial) / FADE_OUT, 0, 1) * s.hint.strength());
        }
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    private static void draw(GuiGraphics g, Shown s, float angle, float alpha) {
        boolean hit = s.hint.hit();
        double scale = Minecraft.getInstance().getWindow().getGuiScale();
        float pixel = (float) (Math.max(1, Math.round(g.guiHeight() * scale / ROWS)) / scale);
        Mark mark = new Mark(g.guiHeight() * (hit ? EXACT : ROUGH), g.guiHeight() * (hit ? HIT_SIZE : 1), pixel);
        Oval oval = Oval.of(g, g.guiHeight() * TIP * 2);
        float sin = Mth.sin(angle), cos = Mth.cos(angle), radius = oval.radius(angle), x = radius * sin, y = -radius * cos;
        int left = Mth.floor((x - mark.half) / pixel) - 1, top = Mth.floor((y - mark.half) / pixel) - 1, size = Mth.ceil(mark.half * 2 / pixel) + 3;
        float[][] solid = new float[size][size];
        for (int i = 1; i < size - 1; i++) for (int j = 1; j < size - 1; j++) {
            float dx = (left + i + 0.5f) * pixel - x, dy = (top + j + 0.5f) * pixel - y;
            solid[i][j] = mark.at(dx * cos + dy * sin, dx * sin - dy * cos);
        }
        Matrix4f pose = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < size; i++) for (int j = 0; j < size; j++) {
            boolean edge = solid[i][j] == 0;
            float a = alpha * (edge ? EDGE_ALPHA * beside(solid, i, j) : (hit ? RED_ALPHA : WHITE_ALPHA) * solid[i][j]);
            if (a > 0) square(b, pose, oval.cx + (left + i) * pixel, oval.cy + (top + j) * pixel, pixel, Math.round(a * 255) << 24 | (edge ? DARK : hit ? RED : WHITE));
        }
        Minimap.plain(b);
    }

    private static float beside(float[][] solid, int i, int j) {
        int last = solid.length - 1;
        return Math.max(Math.max(i > 0 ? solid[i - 1][j] : 0, i < last ? solid[i + 1][j] : 0), Math.max(j > 0 ? solid[i][j - 1] : 0, j < last ? solid[i][j + 1] : 0));
    }

    private static void square(BufferBuilder b, Matrix4f pose, float x, float y, float size, int color) {
        b.addVertex(pose, x, y, 0).setColor(color);
        b.addVertex(pose, x, y + size, 0).setColor(color);
        b.addVertex(pose, x + size, y + size, 0).setColor(color);
        b.addVertex(pose, x + size, y, 0).setColor(color);
    }

    /** A thin bow that swells out to a tip in the middle and thins toward its ends. */
    private record Mark(float half, float size, float pixel) {
        /** How solid it is at a point this far along the bow and this far out, 0 outside it. */
        float at(float along, float out) {
            float bend = size * BEND, off = Mth.sqrt(along * along + (out + bend) * (out + bend)) - bend, widest = Math.max(size * THICK / 2, pixel * 0.55f);
            if (off < -widest || off > widest + size * TIP) return 0;
            float s = (float) Mth.atan2(along, out + bend) * bend, end = Math.abs(s) / half;
            if (end >= 1) return 0;
            float thick = Math.max(size * THICK / 2 * (float) Math.pow(1 - end * end, 0.6), pixel * 0.55f);
            float tip = size * TIP * (float) Math.pow(Math.max(0, 1 - Math.abs(s) / (size * TIP_WIDTH)), SHARP);
            return off <= thick + tip && off >= -thick ? 1 - SOFT_ENDS * end * end : 0;
        }
    }

    private record Oval(float cx, float cy, float side, float top, float bottom) {
        static Oval of(GuiGraphics g, float arrow) {
            float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
            return new Oval(cx, cy, Math.min(g.guiWidth() * SIDE, cx - SCOREBOARD - arrow), g.guiHeight() * TOP, Math.min(g.guiHeight() * BOTTOM, cy - HOTBAR - arrow));
        }

        /** From the middle to the edge in this direction, so a mark always sits where the shooter really is. */
        float radius(float angle) {
            float s = Mth.sin(angle) / side, c = Mth.cos(angle) / (Mth.cos(angle) > 0 ? top : bottom);
            return 1 / Mth.sqrt(s * s + c * c);
        }
    }
}
