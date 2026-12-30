package com.gtnh.imefix;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Polls the current GUI once per client tick and keeps the native IME state in
 * sync.  Everything is wrapped in Throwable guards: a failure must never crash
 * the game.  After repeated failures the handler disables itself.
 */
public final class ClientTickHandler {

    private final Win32ImeBridge bridge = new Win32ImeBridge();

    private Method getMinecraft;
    private Field currentScreen;
    private boolean reflectionReady;

    private Boolean lastWant;
    private String lastScreenName;
    private int errorCount;
    private boolean disabled;

    public ClientTickHandler() {
        try {
            Class<?> mc = Class.forName("net.minecraft.client.Minecraft", false, ClientTickHandler.class.getClassLoader());
            for (String name : new String[] { "getMinecraft", "func_71410_x" }) {
                try {
                    Method m = mc.getDeclaredMethod(name);
                    if (Modifier.isStatic(m.getModifiers())) {
                        m.setAccessible(true);
                        getMinecraft = m;
                        break;
                    }
                } catch (NoSuchMethodException ignored) {}
            }
            for (String name : new String[] { "currentScreen", "field_71462_r" }) {
                try {
                    Field f = mc.getDeclaredField(name);
                    f.setAccessible(true);
                    currentScreen = f;
                    break;
                } catch (NoSuchFieldException ignored) {}
            }
            reflectionReady = getMinecraft != null && currentScreen != null;
        } catch (Throwable t) {
            reflectionReady = false;
            GTNHIMEFix.LOG.warn("[gtnhimefix] Minecraft reflection unavailable: {}", t.toString());
        }
        bridge.initialize();
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END || disabled) {
            return;
        }
        try {
            tick();
        } catch (Throwable t) {
            errorCount++;
            if (errorCount <= 3) {
                GTNHIMEFix.LOG.warn("[gtnhimefix] tick failed ({}): {}", errorCount, t.toString());
            }
            if (errorCount > 100) {
                disabled = true;
                GTNHIMEFix.LOG.error("[gtnhimefix] too many errors, disabling handler");
                bridge.releaseSafely();
            }
        }
    }

    private void tick() throws Exception {
        if (!reflectionReady) {
            return;
        }
        Object mc = getMinecraft.invoke(null);
        if (mc == null) {
            return;
        }
        Object screen = currentScreen.get(mc);

        boolean lwjgl3ifyActive = Lwjgl3ifyCompat.isTextInputActive();
        boolean ownDetected = false;
        boolean want;

        if (screen == null) {
            // In-game / HUD: never let an IME stay attached. If lwjgl3ify's text
            // input counter leaked while a GUI closed, reset it as a safety net.
            if (lwjgl3ifyActive) {
                Lwjgl3ifyCompat.resetTextInput();
                lwjgl3ifyActive = false;
            }
            want = false;
        } else {
            ownDetected = FocusDetector.hasFocusedTextInput(screen);
            // Trust lwjgl3ify's own text-input state for the vanilla/modded
            // fields it hooks through its late mixins, and add our extra GTNH
            // detectors on top of it.
            want = lwjgl3ifyActive || ownDetected;
        }

        String screenName = screen == null ? "<gameplay>" : screen.getClass().getName();
        if (lastWant == null || lastWant.booleanValue() != want || !screenName.equals(lastScreenName)) {
            GTNHIMEFix.LOG.info(
                "[gtnhimefix] IME {} | screen={} | lwjgl3ify={} | detected={} | bridge={}",
                want ? "ACTIVE" : "disabled",
                screenName,
                lwjgl3ifyActive,
                ownDetected,
                bridge.isAvailable());
            lastWant = Boolean.valueOf(want);
            lastScreenName = screenName;
        }
        bridge.setActive(want);
    }
}
