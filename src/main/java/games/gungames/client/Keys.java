package games.gungames.client;

import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

public final class Keys {
    private static final String CATEGORY = "key.categories.gungames";
    public static final KeyMapping SKIP = new KeyMapping("key.gungames.skip", GLFW.GLFW_KEY_X, CATEGORY);
    public static final KeyMapping MAP = new KeyMapping("key.gungames.map", GLFW.GLFW_KEY_M, CATEGORY);

    static void register(RegisterKeyMappingsEvent e) {
        e.register(SKIP);
        e.register(MAP);
    }
}
