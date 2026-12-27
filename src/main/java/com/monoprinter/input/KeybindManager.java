package com.monoprinter.input;

import com.monoprinter.config.KeybindAction;
import com.monoprinter.config.MonoConfig;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Edge-triggered GLFW keyboard and mouse keybind poller synchronized live with {@link MonoConfig}.
 * Changing any key inside the B&W menu takes effect immediately without restarting.
 */
public class KeybindManager {
    private final Map<KeybindAction, Boolean> previousState = new EnumMap<>(KeybindAction.class);
    private int suppressTicks = 0;

    public KeybindManager() {
        for (KeybindAction action : KeybindAction.values()) {
            previousState.put(action, false);
        }
    }

    public void suppressBriefly() {
        this.suppressTicks = 6;
    }

    public void tick(MinecraftClient client, MonoConfig config, Consumer<KeybindAction> onTriggered) {
        if (client == null || client.getWindow() == null || config == null) {
            return;
        }
        long handle = client.getWindow().getHandle();

        if (suppressTicks > 0) {
            suppressTicks--;
            syncStatesOnly(handle, config);
            return;
        }

        if (client.currentScreen != null) {
            syncStatesOnly(handle, config);
            return;
        }

        for (KeybindAction action : KeybindAction.values()) {
            int code = config.getKeybind(action);
            boolean pressed = isCodePressed(handle, code);
            boolean wasPressed = previousState.getOrDefault(action, false);
            previousState.put(action, pressed);

            if (pressed && !wasPressed) {
                onTriggered.accept(action);
            }
        }
    }

    private void syncStatesOnly(long handle, MonoConfig config) {
        for (KeybindAction action : KeybindAction.values()) {
            previousState.put(action, isCodePressed(handle, config.getKeybind(action)));
        }
    }

    private boolean isCodePressed(long windowHandle, int code) {
        if (code == KeybindAction.UNBOUND || code == GLFW.GLFW_KEY_UNKNOWN) {
            return false;
        }
        if (KeybindAction.isMouseCode(code)) {
            int btn = KeybindAction.decodeMouseButton(code);
            return btn >= 0 && btn <= GLFW.GLFW_MOUSE_BUTTON_LAST
                    && GLFW.glfwGetMouseButton(windowHandle, btn) == GLFW.GLFW_PRESS;
        }
        return code >= GLFW.GLFW_KEY_SPACE && code <= GLFW.GLFW_KEY_LAST
                && GLFW.glfwGetKey(windowHandle, code) == GLFW.GLFW_PRESS;
    }
}
