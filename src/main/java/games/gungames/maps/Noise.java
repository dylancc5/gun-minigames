package games.gungames.maps;

import net.minecraft.util.Mth;

/** Stateless noise: the same inputs give the same map in every world. */
final class Noise {
    /** Uniform in [0, 1). */
    static double at(int x, int y, int z, int salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L ^ salt * 0xD6E8FEB86659FD93L;
        h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
        h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
        return ((h ^ h >>> 32) >>> 11) * 0x1.0p-53;
    }

    static int pick(int x, int y, int z, int salt, int bound) { return (int) (at(x, y, z, salt) * bound); }

    /** Smooth 2D noise in [0, 1] with features about {@code scale} blocks wide. */
    static double smooth(double x, double z, double scale, int salt) {
        double u = x / scale, v = z / scale;
        int i = Mth.floor(u), j = Mth.floor(v);
        double fu = Mth.smoothstep(u - i), fv = Mth.smoothstep(v - j);
        return Mth.lerp2(fu, fv, at(i, 0, j, salt), at(i + 1, 0, j, salt), at(i, 0, j + 1, salt), at(i + 1, 0, j + 1, salt));
    }
}
