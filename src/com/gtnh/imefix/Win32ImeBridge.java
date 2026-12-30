package com.gtnh.imefix;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.ptr.IntByReference;

/**
 * Windows IME control via imm32/user32 (JNA).  This is the same strategy as the
 * long-standing 1.7.10 InputMethodBlocker: when text input is not wanted, cancel
 * the composition, close the IME and detach its context from the game window;
 * when a text field gains focus, restore that context and open the IME.
 *
 * All native calls are guarded; on non-Windows or if JNA fails to load the mod
 * simply stays inactive without affecting the game.
 */
final class Win32ImeBridge {

    private static final int NI_COMPOSITIONSTR = 0x0004;
    private static final int CPS_CANCEL = 0x0004;

    public static class RECT extends Structure {
        public int left;
        public int top;
        public int right;
        public int bottom;

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("left", "top", "right", "bottom");
        }
    }

    private interface User32 extends Library {
        Pointer GetForegroundWindow();
        int GetWindowThreadProcessId(Pointer hwnd, IntByReference pid);
        boolean IsWindow(Pointer hwnd);
        boolean GetClientRect(Pointer hwnd, RECT rect);
    }

    private interface Kernel32 extends Library {
        int GetCurrentProcessId();
    }

    private interface Imm32 extends Library {
        Pointer ImmGetContext(Pointer hwnd);
        Pointer ImmAssociateContext(Pointer hwnd, Pointer himc);
        boolean ImmReleaseContext(Pointer hwnd, Pointer himc);
        boolean ImmSetOpenStatus(Pointer himc, boolean open);
        boolean ImmNotifyIME(Pointer himc, int action, int index, int value);
    }

    private User32 user32;
    private Kernel32 kernel32;
    private Imm32 imm32;

    private boolean initialized;
    private boolean available;
    private boolean nativeLoadAttempted;

    private Pointer detachedWindow;
    private Pointer savedContext;
    private boolean detached;

    private Boolean lastReportedState;
    private Pointer lastActiveWindow;
    private int lastClientWidth = -1;
    private int lastClientHeight = -1;
    private int errorCount;

    synchronized void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            String os = System.getProperty("os.name", "");
            String arch = System.getProperty("os.arch", "");
            if (!os.toLowerCase(Locale.ROOT).contains("win") || !arch.contains("64")) {
                GTNHIMEFix.LOG.info("[gtnhimefix] IME bridge disabled on unsupported platform: {} / {}", os, arch);
                return;
            }
            loadNative();
        } catch (Throwable t) {
            available = false;
            GTNHIMEFix.LOG.warn("[gtnhimefix] IME bridge unavailable (no crash): {}", t.toString());
        }
    }

    private void loadNative() {
        if (nativeLoadAttempted) {
            return;
        }
        nativeLoadAttempted = true;
        user32 = (User32) Native.load("user32", User32.class);
        kernel32 = (Kernel32) Native.load("kernel32", Kernel32.class);
        imm32 = (Imm32) Native.load("imm32", Imm32.class);
        available = true;
        GTNHIMEFix.LOG.info("[gtnhimefix] Windows IME bridge loaded");
    }

    synchronized boolean isAvailable() {
        return available;
    }

    /**
     * Called every tick.  "inactive" is enforced on every tick because other
     * software (lwjgl3ify/SDL, IME itself) can re-enable the IME at any time.
     * "active" is applied on state changes and when the game window becomes
     * foreground again.
     */
    synchronized void setActive(boolean active) {
        if (!available || !initialized) {
            return;
        }
        try {
            if (active) {
                Pointer foreground = foregroundWindowOfThisProcess();
                int width = -1;
                int height = -1;
                if (foreground != null) {
                    RECT rect = new RECT();
                    if (user32.GetClientRect(foreground, rect)) {
                        width = rect.right - rect.left;
                        height = rect.bottom - rect.top;
                    }
                }
                if (Boolean.TRUE.equals(lastReportedState)
                    && lastActiveWindow != null
                    && foreground != null
                    && samePointer(lastActiveWindow, foreground)
                    && width == lastClientWidth
                    && height == lastClientHeight) {
                    return;
                }
                activate(foreground);
                lastActiveWindow = foreground != null ? foreground : detachedWindow;
                lastClientWidth = width;
                lastClientHeight = height;
            } else {
                deactivate();
                lastActiveWindow = null;
                lastClientWidth = -1;
                lastClientHeight = -1;
            }
            if (!Boolean.valueOf(active).equals(lastReportedState)) {
                lastReportedState = Boolean.valueOf(active);
            }
        } catch (Throwable t) {
            errorCount++;
            if (errorCount <= 3) {
                GTNHIMEFix.LOG.warn("[gtnhimefix] native IME call failed ({}): {}", errorCount, t.toString());
            }
            if (errorCount > 20) {
                available = false;
                GTNHIMEFix.LOG.error("[gtnhimefix] disabling native IME bridge after repeated failures");
            }
        }
    }

    synchronized void releaseSafely() {
        try {
            restoreDetachedWindow();
        } catch (Throwable ignored) {}
    }

    private static boolean samePointer(Pointer a, Pointer b) {
        return a == b || (a != null && b != null && a.equals(b));
    }

    private Pointer foregroundWindowOfThisProcess() {
        Pointer hwnd = user32.GetForegroundWindow();
        if (hwnd == null) {
            return null;
        }
        IntByReference pid = new IntByReference();
        user32.GetWindowThreadProcessId(hwnd, pid);
        if (pid.getValue() == kernel32.GetCurrentProcessId()) {
            return hwnd;
        }
        return null;
    }

    private void closeImeOnWindow(Pointer hwnd) {
        if (hwnd == null || imm32 == null) {
            return;
        }
        Pointer context = imm32.ImmGetContext(hwnd);
        if (context == null) {
            return;
        }
        try {
            imm32.ImmNotifyIME(context, NI_COMPOSITIONSTR, CPS_CANCEL, 0);
            imm32.ImmSetOpenStatus(context, false);
        } finally {
            imm32.ImmReleaseContext(hwnd, context);
        }
    }

    private void closeImeOnContext(Pointer context) {
        if (context == null || imm32 == null) {
            return;
        }
        imm32.ImmNotifyIME(context, NI_COMPOSITIONSTR, CPS_CANCEL, 0);
        imm32.ImmSetOpenStatus(context, false);
    }

    private void restoreDetachedWindow() {
        if (!detached) {
            resetDetachedState();
            return;
        }
        try {
            if (detachedWindow != null && savedContext != null && user32.IsWindow(detachedWindow)) {
                imm32.ImmAssociateContext(detachedWindow, savedContext);
            }
        } finally {
            resetDetachedState();
        }
    }

    private void resetDetachedState() {
        detachedWindow = null;
        savedContext = null;
        detached = false;
    }

    private void deactivate() {
        Pointer hwnd = foregroundWindowOfThisProcess();
        if (hwnd == null) {
            return;
        }
        if (detached && detachedWindow != null && samePointer(detachedWindow, hwnd)) {
            closeImeOnWindow(hwnd);
            return;
        }
        if (detached) {
            restoreDetachedWindow();
        }
        closeImeOnWindow(hwnd);
        Pointer previousContext = imm32.ImmAssociateContext(hwnd, null);
        if (previousContext != null) {
            detachedWindow = hwnd;
            savedContext = previousContext;
            detached = true;
        }
    }

    private void activate(Pointer foreground) {
        Pointer hwnd = foreground;
        if (hwnd == null) {
            if (detached && detachedWindow != null && user32.IsWindow(detachedWindow)) {
                hwnd = detachedWindow;
            } else {
                return;
            }
        }
        if (detached) {
            if (savedContext != null) {
                closeImeOnContext(savedContext);
                imm32.ImmAssociateContext(hwnd, savedContext);
            }
            resetDetachedState();
        }
        Pointer context = imm32.ImmGetContext(hwnd);
        if (context != null) {
            try {
                imm32.ImmSetOpenStatus(context, true);
            } finally {
                imm32.ImmReleaseContext(hwnd, context);
            }
        }
    }
}
