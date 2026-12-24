package dev.slaphands;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

public final class Keys {
    public static final KeyMapping CHARGE = key("charge", GLFW.GLFW_KEY_R);
    public static final KeyMapping FLICK = key("flick", GLFW.GLFW_KEY_V);
    public static final KeyMapping GESTURE = key("gesture", GLFW.GLFW_KEY_G);

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.slaphands." + name, InputConstants.Type.KEYSYM, code, "key.categories.slaphands");
    }

    static void register(RegisterKeyMappingsEvent event) {
        event.register(CHARGE);
        event.register(FLICK);
        event.register(GESTURE);
    }

    private Keys() {
    }
}
