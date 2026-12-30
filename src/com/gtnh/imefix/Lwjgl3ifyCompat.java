package com.gtnh.imefix;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * Soft compatibility with lwjgl3ify's built-in SDL text-input handling.
 * No compile-time dependency: if lwjgl3ify (or its internal field) is absent,
 * these methods quietly return false / do nothing.
 */
final class Lwjgl3ifyCompat {

    private static boolean resolved;
    private static boolean available;
    private static Field textInputDepthField;
    private static Method isTextInputActiveMethod;
    private static Method resetTextInputMethod;

    private Lwjgl3ifyCompat() {}

    private static synchronized void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        try {
            Class<?> handler = Class.forName(
                "me.eigenraven.lwjgl3ify.client.TextFieldHandler",
                false,
                Lwjgl3ifyCompat.class.getClassLoader());
            try {
                isTextInputActiveMethod = handler.getMethod("isTextInputActive");
            } catch (NoSuchMethodException ignored) {}
            try {
                textInputDepthField = handler.getDeclaredField("textInputDepth");
                textInputDepthField.setAccessible(true);
            } catch (NoSuchFieldException ignored) {}
            try {
                resetTextInputMethod = handler.getMethod("resetTextInput");
            } catch (NoSuchMethodException ignored) {}
            available = isTextInputActiveMethod != null || textInputDepthField != null;
        } catch (Throwable t) {
            available = false;
        }
    }

    static boolean isTextInputActive() {
        resolve();
        if (!available) {
            return false;
        }
        try {
            if (isTextInputActiveMethod != null) {
                Object result = isTextInputActiveMethod.invoke(null);
                return Boolean.TRUE.equals(result);
            }
            return textInputDepthField.getInt(null) > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    static void resetTextInput() {
        resolve();
        if (resetTextInputMethod == null) {
            return;
        }
        try {
            resetTextInputMethod.invoke(null);
        } catch (Throwable ignored) {}
    }

    private static boolean borderlessChecked;
    private static boolean borderlessApplied;

    /**
     * Exclusive fullscreen (SDL_WINDOW_FULLSCREEN) prevents the Windows IME
     * candidate window from being drawn above the game. lwjgl3ify has a
     * supported "borderless replaces fullscreen" mode which keeps F11 fullscreen
     * but makes it a normal borderless window, so IME popups can show on top.
     *
     * The setting is a public static boolean in lwjgl3ify's Config, read every
     * time Display.setFullscreen(...) is called. We enable it at mod init so
     * even future F11 toggles stay borderless. Can be opted out with
     * -Dgtnhimefix.borderlessFullscreen=false.
     */
    static boolean enableBorderlessFullscreen() {
        if (borderlessChecked) {
            return borderlessApplied;
        }
        borderlessChecked = true;
        if ("false".equalsIgnoreCase(System.getProperty("gtnhimefix.borderlessFullscreen", "true"))) {
            return false;
        }
        try {
            Class<?> config = Class.forName(
                "me.eigenraven.lwjgl3ify.core.Config",
                false,
                Lwjgl3ifyCompat.class.getClassLoader());
            Field field = config.getField("WINDOW_BORDERLESS_REPLACES_FULLSCREEN");
            if (field.getType() == boolean.class && !Modifier.isFinal(field.getModifiers())) {
                field.setBoolean(null, true);
                borderlessApplied = true;
            }
        } catch (Throwable ignored) {
            borderlessApplied = false;
        }
        return borderlessApplied;
    }
}
