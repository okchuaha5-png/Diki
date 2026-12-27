package com.monoprinter.config;

import org.lwjgl.glfw.GLFW;

/**
 * All user-configurable keybind actions editable directly inside the MonoPrinter menu.
 * Mouse buttons are encoded as negative values: {@code -(button + 100)}.
 * {@code UNBOUND = 0} means unbound.
 */
public enum KeybindAction {
    OPEN_MENU("open_menu", "Mở Menu (Open Menu)", GLFW.GLFW_KEY_RIGHT_SHIFT),
    TOGGLE_PRINTER("toggle_printer", "Bật / Tắt Printer", GLFW.GLFW_KEY_P),
    TOGGLE_RENDER("toggle_render", "Bật / Tắt Hologram", GLFW.GLFW_KEY_H),
    SET_ORIGIN_HERE("set_origin_here", "Đặt vị trí tại đây", GLFW.GLFW_KEY_G),
    ROTATE_SCHEMATIC("rotate_schematic", "Xoay Schematic 90°", GLFW.GLFW_KEY_R),
    LAYER_UP("layer_up", "Tăng tầng (+1 Y)", GLFW.GLFW_KEY_PAGE_UP),
    LAYER_DOWN("layer_down", "Giảm tầng (-1 Y)", GLFW.GLFW_KEY_PAGE_DOWN),
    CYCLE_LAYER_MODE("cycle_layer_mode", "Đổi chế độ tầng", GLFW.GLFW_KEY_L);

    public static final int UNBOUND = 0;

    private final String id;
    private final String label;
    private final int defaultCode;

    KeybindAction(String id, String label, int defaultCode) {
        this.id = id;
        this.label = label;
        this.defaultCode = defaultCode;
    }

    public String getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public int getDefaultCode() {
        return defaultCode;
    }

    public static int encodeMouseButton(int button) {
        return -(button + 100);
    }

    public static boolean isMouseCode(int code) {
        return code <= -100;
    }

    public static int decodeMouseButton(int code) {
        return -(code + 100);
    }

    public static String formatKeyCode(int code) {
        if (code == UNBOUND || code == GLFW.GLFW_KEY_UNKNOWN) {
            return "NONE";
        }
        if (isMouseCode(code)) {
            int btn = decodeMouseButton(code);
            return switch (btn) {
                case GLFW.GLFW_MOUSE_BUTTON_LEFT -> "MOUSE 1";
                case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> "MOUSE 2";
                case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> "MOUSE 3";
                default -> "MOUSE " + (btn + 1);
            };
        }
        return switch (code) {
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "RALT";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LALT";
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            case GLFW.GLFW_KEY_TAB -> "TAB";
            case GLFW.GLFW_KEY_ENTER -> "ENTER";
            case GLFW.GLFW_KEY_BACKSPACE -> "BACKSPACE";
            case GLFW.GLFW_KEY_INSERT -> "INSERT";
            case GLFW.GLFW_KEY_DELETE -> "DELETE";
            case GLFW.GLFW_KEY_HOME -> "HOME";
            case GLFW.GLFW_KEY_END -> "END";
            case GLFW.GLFW_KEY_PAGE_UP -> "PG UP";
            case GLFW.GLFW_KEY_PAGE_DOWN -> "PG DN";
            case GLFW.GLFW_KEY_UP -> "UP";
            case GLFW.GLFW_KEY_DOWN -> "DOWN";
            case GLFW.GLFW_KEY_LEFT -> "LEFT";
            case GLFW.GLFW_KEY_RIGHT -> "RIGHT";
            case GLFW.GLFW_KEY_CAPS_LOCK -> "CAPS";
            case GLFW.GLFW_KEY_GRAVE_ACCENT -> "`";
            case GLFW.GLFW_KEY_MINUS -> "-";
            case GLFW.GLFW_KEY_EQUAL -> "=";
            case GLFW.GLFW_KEY_LEFT_BRACKET -> "[";
            case GLFW.GLFW_KEY_RIGHT_BRACKET -> "]";
            case GLFW.GLFW_KEY_BACKSLASH -> "\\";
            case GLFW.GLFW_KEY_SEMICOLON -> ";";
            case GLFW.GLFW_KEY_APOSTROPHE -> "'";
            case GLFW.GLFW_KEY_COMMA -> ",";
            case GLFW.GLFW_KEY_PERIOD -> ".";
            case GLFW.GLFW_KEY_SLASH -> "/";
            default -> {
                if (code >= GLFW.GLFW_KEY_F1 && code <= GLFW.GLFW_KEY_F25) {
                    yield "F" + (code - GLFW.GLFW_KEY_F1 + 1);
                }
                if (code >= GLFW.GLFW_KEY_KP_0 && code <= GLFW.GLFW_KEY_KP_9) {
                    yield "NUM " + (code - GLFW.GLFW_KEY_KP_0);
                }
                if (code >= GLFW.GLFW_KEY_A && code <= GLFW.GLFW_KEY_Z) {
                    yield String.valueOf((char) code);
                }
                if (code >= GLFW.GLFW_KEY_0 && code <= GLFW.GLFW_KEY_9) {
                    yield String.valueOf((char) code);
                }
                try {
                    String name = GLFW.glfwGetKeyName(code, 0);
                    if (name != null && !name.isBlank()) {
                        yield name.toUpperCase();
                    }
                } catch (Throwable ignored) {
                }
                yield "KEY " + code;
            }
        };
    }
}
