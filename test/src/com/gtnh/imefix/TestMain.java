package com.gtnh.imefix;

import java.lang.reflect.Field;

import com.gtnewhorizons.angelica.client.gui.FontConfigScreen;
import com.gtnewhorizons.modularui.common.internal.wrapper.ModularGui;
import com.gtnewhorizons.modularui.common.widget.textfield.TextFieldWidget;

import appeng.client.gui.implementations.GuiCraftAmount;
import appeng.client.gui.implementations.GuiMEMonitorable;
import codechicken.nei.LayoutManager;
import codechicken.nei.recipe.GuiRecipe;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import serverutils.lib.gui.misc.GuiButtonListBase;

/** Standalone logic test (not part of the shipped mod). */
public final class TestMain {

    private static int passed;
    private static int failed;

    private static final class FakeScreen {
        GuiTextField textField = new GuiTextField();
        Object other = new Object();
    }

    private static void check(String name, boolean actual, boolean expected) {
        if (actual == expected) {
            passed++;
            System.out.println("PASS  " + name);
        } else {
            failed++;
            System.out.println("FAIL  " + name + " expected=" + expected + " actual=" + actual);
        }
    }

    public static void main(String[] args) throws Exception {
        // 1. generic direct GuiTextField field + SRG focus method
        FakeScreen fs = new FakeScreen();
        check("generic GuiTextField unfocused", FocusDetector.hasFocusedTextInput(fs), false);
        fs.textField.setFocused(true);
        check("generic GuiTextField focused", FocusDetector.hasFocusedTextInput(fs), true);
        fs.textField.setFocused(false);

        // 2. always-enabled vanilla screens
        check("GuiChat always on", FocusDetector.hasFocusedTextInput(new GuiChat()), true);

        // 3. NEI static LayoutManager.searchField with focused()
        GuiContainer container = new GuiContainer();
        check("NEI search unfocused", FocusDetector.hasFocusedTextInput(container), false);
        LayoutManager.searchField.setFocusedState(true);
        check("NEI search focused", FocusDetector.hasFocusedTextInput(container), true);
        LayoutManager.searchField.setFocusedState(false);
        LayoutManager.quantity.setFocusedState(true);
        check("NEI quantity focused", FocusDetector.hasFocusedTextInput(container), true);
        LayoutManager.quantity.setFocusedState(false);

        // 4. NEI GuiRecipe static searchField
        GuiRecipe recipe = new GuiRecipe();
        check("NEI recipe search unfocused", FocusDetector.hasFocusedTextInput(recipe), false);
        Field rf = GuiRecipe.class.getDeclaredField("searchField");
        rf.setAccessible(true);
        ((codechicken.nei.TextField) rf.get(null)).setFocusedState(true);
        check("NEI recipe search focused", FocusDetector.hasFocusedTextInput(recipe), true);
        ((codechicken.nei.TextField) rf.get(null)).setFocusedState(false);

        // 5. AE2 MEGuiTextField via whitelisted path / isFocused
        GuiMEMonitorable terminal = new GuiMEMonitorable();
        check("AE2 terminal search unfocused", FocusDetector.hasFocusedTextInput(terminal), false);
        terminal.testSearchField().setFocused(true);
        check("AE2 terminal search focused", FocusDetector.hasFocusedTextInput(terminal), true);

        // 6. AE2 GuiCraftAmount amount box is intentionally NOT auto-enabled
        GuiCraftAmount craft = new GuiCraftAmount();
        craft.testAmountField().setFocused(true);
        check("AE2 craft amount excluded", FocusDetector.hasFocusedTextInput(craft), false);

        // 7. ModularUI 1 path
        ModularGui mg = new ModularGui();
        check("ModularUI no focus", FocusDetector.hasFocusedTextInput(mg), false);
        mg.testContext().testCursor().setFocused(new TextFieldWidget());
        check("ModularUI text widget focused", FocusDetector.hasFocusedTextInput(mg), true);
        mg.testContext().testCursor().setFocused(new Object());
        check("ModularUI non-text widget ignored", FocusDetector.hasFocusedTextInput(mg), false);

        // 8. Angelica FontConfigScreen direct GuiTextField fields
        FontConfigScreen font = new FontConfigScreen();
        font.testSearchBox().setFocused(true);
        check("Angelica searchBox focused", FocusDetector.hasFocusedTextInput(font), true);
        font.testSearchBox().setFocused(false);

        // 9. ServerUtilities TextBox
        GuiButtonListBase list = new GuiButtonListBase();
        check("ServerUtilities search unfocused", FocusDetector.hasFocusedTextInput(list), false);
        list.testSearchBox().setFocused(true);
        check("ServerUtilities search focused", FocusDetector.hasFocusedTextInput(list), true);

        // 10. lwjgl3ify compatibility (private static field fallback)
        me.eigenraven.lwjgl3ify.client.TextFieldHandler.testSetDepth(0);
        check("lwjgl3ify depth 0 -> false", Lwjgl3ifyCompat.isTextInputActive(), false);
        me.eigenraven.lwjgl3ify.client.TextFieldHandler.testSetDepth(2);
        check("lwjgl3ify depth 2 -> true", Lwjgl3ifyCompat.isTextInputActive(), true);
        Lwjgl3ifyCompat.resetTextInput();
        check("lwjgl3ify reset -> false", Lwjgl3ifyCompat.isTextInputActive(), false);
        check(
            "lwjgl3ify borderless fullscreen flag enabled",
            Lwjgl3ifyCompat.enableBorderlessFullscreen()
                && me.eigenraven.lwjgl3ify.core.Config.WINDOW_BORDERLESS_REPLACES_FULLSCREEN,
            true);

        // 11. native JNA bridge loads and calls do not throw on host
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
            Win32ImeBridge bridge = new Win32ImeBridge();
            bridge.initialize();
            System.out.println("INFO  Win32ImeBridge.isAvailable=" + bridge.isAvailable());
            check("Win32 IME bridge available on Windows", bridge.isAvailable(), true);
            bridge.setActive(false);
            bridge.setActive(true);
            bridge.setActive(false);
            bridge.releaseSafely();
            check("Win32 IME bridge calls completed", true, true);
        }

        System.out.println("RESULT passed=" + passed + " failed=" + failed);
        if (failed != 0) {
            System.exit(1);
        }
    }
}
