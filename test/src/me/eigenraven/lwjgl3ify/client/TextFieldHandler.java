package me.eigenraven.lwjgl3ify.client;
public final class TextFieldHandler {
    private static int textInputDepth = 0;
    public static void resetTextInput() { textInputDepth = 0; }
    public static void testSetDepth(int d) { textInputDepth = d; }
}