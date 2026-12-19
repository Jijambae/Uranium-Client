package com.example.client.keybind;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.sdl.SDLScancode;

import java.util.HashMap;
import java.util.Map;

/**
 * Bridges the legacy GLFW key values stored by Uranium Control and the physical
 * SDL scancodes reported by Minecraft 26.4 in KeyEvent.key().
 * Persisted settings intentionally remain GLFW-compatible.
 */
public final class KeyCodeAdapter {
    public static final int UNMAPPED = -1;

    private static final Map<Integer, Integer> GLFW_TO_SDL = new HashMap<>();
    private static final Map<Integer, Integer> SDL_TO_GLFW = new HashMap<>();

    static {
        // Printable keys. These are physical-key mappings, not layout characters.
        bind(32, InputConstants.KEY_SPACE);
        bind(39, InputConstants.KEY_APOSTROPHE);
        bind(44, InputConstants.KEY_COMMA);
        bind(45, InputConstants.KEY_MINUS);
        bind(46, InputConstants.KEY_PERIOD);
        bind(47, InputConstants.KEY_SLASH);

        int[] digits = {
                InputConstants.KEY_0, InputConstants.KEY_1, InputConstants.KEY_2,
                InputConstants.KEY_3, InputConstants.KEY_4, InputConstants.KEY_5,
                InputConstants.KEY_6, InputConstants.KEY_7, InputConstants.KEY_8,
                InputConstants.KEY_9
        };
        for (int i = 0; i < digits.length; i++) bind(48 + i, digits[i]);

        bind(59, InputConstants.KEY_SEMICOLON);
        bind(61, InputConstants.KEY_EQUALS);

        int[] letters = {
                InputConstants.KEY_A, InputConstants.KEY_B, InputConstants.KEY_C,
                InputConstants.KEY_D, InputConstants.KEY_E, InputConstants.KEY_F,
                InputConstants.KEY_G, InputConstants.KEY_H, InputConstants.KEY_I,
                InputConstants.KEY_J, InputConstants.KEY_K, InputConstants.KEY_L,
                InputConstants.KEY_M, InputConstants.KEY_N, InputConstants.KEY_O,
                InputConstants.KEY_P, InputConstants.KEY_Q, InputConstants.KEY_R,
                InputConstants.KEY_S, InputConstants.KEY_T, InputConstants.KEY_U,
                InputConstants.KEY_V, InputConstants.KEY_W, InputConstants.KEY_X,
                InputConstants.KEY_Y, InputConstants.KEY_Z
        };
        for (int i = 0; i < letters.length; i++) bind(65 + i, letters[i]);

        bind(91, InputConstants.KEY_LBRACKET);
        bind(92, InputConstants.KEY_BACKSLASH);
        bind(93, InputConstants.KEY_RBRACKET);
        bind(96, InputConstants.KEY_GRAVE);
        bind(161, SDLScancode.SDL_SCANCODE_NONUSBACKSLASH);
        bind(162, SDLScancode.SDL_SCANCODE_NONUSHASH);

        // Navigation and system keys.
        bind(256, InputConstants.KEY_ESCAPE);
        bind(257, InputConstants.KEY_RETURN);
        bind(258, InputConstants.KEY_TAB);
        bind(259, InputConstants.KEY_BACKSPACE);
        bind(260, InputConstants.KEY_INSERT);
        bind(261, InputConstants.KEY_DELETE);
        bind(262, InputConstants.KEY_RIGHT);
        bind(263, InputConstants.KEY_LEFT);
        bind(264, InputConstants.KEY_DOWN);
        bind(265, InputConstants.KEY_UP);
        bind(266, InputConstants.KEY_PAGEUP);
        bind(267, InputConstants.KEY_PAGEDOWN);
        bind(268, InputConstants.KEY_HOME);
        bind(269, InputConstants.KEY_END);
        bind(280, InputConstants.KEY_CAPSLOCK);
        bind(281, InputConstants.KEY_SCROLLLOCK);
        bind(282, InputConstants.KEY_NUMLOCK);
        bind(283, InputConstants.KEY_PRINTSCREEN);
        bind(284, InputConstants.KEY_PAUSE);

        int[] functionKeys = {
                InputConstants.KEY_F1, InputConstants.KEY_F2, InputConstants.KEY_F3,
                InputConstants.KEY_F4, InputConstants.KEY_F5, InputConstants.KEY_F6,
                InputConstants.KEY_F7, InputConstants.KEY_F8, InputConstants.KEY_F9,
                InputConstants.KEY_F10, InputConstants.KEY_F11, InputConstants.KEY_F12,
                InputConstants.KEY_F13, InputConstants.KEY_F14, InputConstants.KEY_F15,
                InputConstants.KEY_F16, InputConstants.KEY_F17, InputConstants.KEY_F18,
                InputConstants.KEY_F19, InputConstants.KEY_F20, InputConstants.KEY_F21,
                InputConstants.KEY_F22, InputConstants.KEY_F23, InputConstants.KEY_F24
        };
        for (int i = 0; i < functionKeys.length; i++) bind(290 + i, functionKeys[i]);

        int[] numpadKeys = {
                InputConstants.KEY_NUMPAD0, InputConstants.KEY_NUMPAD1, InputConstants.KEY_NUMPAD2,
                InputConstants.KEY_NUMPAD3, InputConstants.KEY_NUMPAD4, InputConstants.KEY_NUMPAD5,
                InputConstants.KEY_NUMPAD6, InputConstants.KEY_NUMPAD7, InputConstants.KEY_NUMPAD8,
                InputConstants.KEY_NUMPAD9
        };
        for (int i = 0; i < numpadKeys.length; i++) bind(320 + i, numpadKeys[i]);

        bind(330, SDLScancode.SDL_SCANCODE_KP_PERIOD);
        bind(331, SDLScancode.SDL_SCANCODE_KP_DIVIDE);
        bind(332, InputConstants.KEY_MULTIPLY);
        bind(333, SDLScancode.SDL_SCANCODE_KP_MINUS);
        bind(334, InputConstants.KEY_ADD);
        bind(335, InputConstants.KEY_NUMPADENTER);
        bind(336, InputConstants.KEY_NUMPADEQUALS);

        // Modifier and context-menu keys.
        bind(340, InputConstants.KEY_LSHIFT);
        bind(341, InputConstants.KEY_LCONTROL);
        bind(342, InputConstants.KEY_LALT);
        bind(343, InputConstants.KEY_LGUI);
        bind(344, InputConstants.KEY_RSHIFT);
        bind(345, InputConstants.KEY_RCONTROL);
        bind(346, InputConstants.KEY_RALT);
        bind(347, InputConstants.KEY_RGUI);
        bind(348, SDLScancode.SDL_SCANCODE_APPLICATION);
    }

    private KeyCodeAdapter() { }

    private static void bind(int glfwKey, int sdlScancode) {
        GLFW_TO_SDL.put(glfwKey, sdlScancode);
        SDL_TO_GLFW.putIfAbsent(sdlScancode, glfwKey);
    }

    /** Converts a legacy GLFW key code to the physical SDL scancode used by Minecraft 26.4. */
    public static int toMinecraftScancode(int glfwKey) {
        return GLFW_TO_SDL.getOrDefault(glfwKey, UNMAPPED);
    }

    /** Converts a Minecraft physical SDL scancode back to Uranium's persisted GLFW key code. */
    public static int toGlfwKey(int sdlScancode) {
        return SDL_TO_GLFW.getOrDefault(sdlScancode, UNMAPPED);
    }
}
