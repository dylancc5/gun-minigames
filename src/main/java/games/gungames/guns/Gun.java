package games.gungames.guns;

import net.minecraft.resources.ResourceLocation;

/** @param tier 1 (weakest) to 5; {@link #SPECIAL} for launchers and the minigun */
public record Gun(ResourceLocation id, String type, int tier, double secondsToKill) {
    public static final int SPECIAL = 6;
}
