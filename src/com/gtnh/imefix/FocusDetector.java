package com.gtnh.imefix;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Safe, bounded text-input focus detection.
 *
 * Design notes:
 *  - Never walks arbitrary object graphs (a previous 1.7.10 IME mod froze the
 *    game by doing that on the main menu).  Only direct fields of the current
 *    screen and explicitly curated dotted paths are inspected.
 *  - Every reflective access is guarded; missing mods/fields simply mean
 *    "not focused".
 *  - Works with Minecraft 1.7.10 production SRG names (func_146206_l) and the
 *    deobfuscated dev name (isFocused).
 */
final class FocusDetector {

    private static final String[] FOCUS_METHOD_NAMES = new String[] { "isFocused", "func_146206_l", "focused" };

    private static final Set<String> ALWAYS_ENABLED_SCREENS = new HashSet<String>(Arrays.asList(
        "net.minecraft.client.gui.GuiChat",
        "net.minecraft.client.gui.inventory.GuiEditSign",
        "net.minecraft.client.gui.GuiCommandBlock",
        "net.minecraft.client.gui.GuiCreateWorld",
        "net.minecraft.client.gui.GuiScreenBook",
        "net.minecraft.client.gui.GuiRenameWorld",
        "net.minecraft.client.gui.GuiScreenAddServer",
        "net.minecraft.client.gui.GuiScreenServerList"));

    /** screen class name -> field path(s) (dotted) that may hold a focused text field */
    private static final Map<String, String[]> PATH_BINDINGS = new HashMap<String, String[]>();
    static {
        PATH_BINDINGS.put("com.gtnewhorizons.angelica.client.gui.FontConfigScreen", new String[] { "searchBox", "testArea" });
        PATH_BINDINGS.put("codechicken.nei.GuiPotionCreator", new String[] { "durationField" });
        PATH_BINDINGS.put("codechicken.nei.config.GuiOptionList", new String[] { "slot.options.textField" });
        PATH_BINDINGS.put("codechicken.nei.config.preset.GuiPresetSettings", new String[] { "leftPanel.nameField", "rightPanel.searchField" });
        PATH_BINDINGS.put("serverutils.lib.gui.misc.GuiButtonListBase", new String[] { "searchBox" });
        PATH_BINDINGS.put("serverutils.lib.gui.misc.GuiSelectItemStack", new String[] { "searchBox" });
        PATH_BINDINGS.put("serverutils.client.gui.teams.GuiCreateTeam", new String[] { "textBoxId" });
        PATH_BINDINGS.put("serverutils.client.gui.ranks.GuiAddRank", new String[] { "textBoxId" });
        PATH_BINDINGS.put("serverutils.lib.gui.misc.GuiEditConfigValue", new String[] { "textBox" });
        // Applied Energistics 2 screens whose text fields are MEGuiTextField
        // (not a GuiTextField subclass, so the generic field scan cannot see them).
        // AE2 "Craft Amount" selection screens (GuiCraftAmount) are intentionally
        // NOT listed: they auto-focus their amount box on open and enabling the IME
        // there is unwanted.
        PATH_BINDINGS.put("appeng.client.gui.implementations.GuiMEMonitorable", new String[] { "searchField" });
        PATH_BINDINGS.put("appeng.client.gui.implementations.GuiCraftingCPU", new String[] { "searchField" });
        PATH_BINDINGS.put("appeng.client.gui.implementations.GuiCraftConfirm", new String[] { "searchField" });
        PATH_BINDINGS.put("appeng.client.gui.implementations.GuiLevelEmitter", new String[] { "amountTextField" });
        PATH_BINDINGS.put("appeng.client.gui.implementations.GuiRenamer", new String[] { "textField" });
        PATH_BINDINGS.put("appeng.client.gui.implementations.GuiOreFilter", new String[] { "textField" });
        PATH_BINDINGS.put("appeng.client.gui.implementations.GuiPatternItemRenamer", new String[] { "textField" });
        PATH_BINDINGS.put("appeng.client.gui.implementations.GuiQuartzKnife", new String[] { "textField" });
        PATH_BINDINGS.put("appeng.client.gui.implementations.GuiOptimizePatterns", new String[] { "amountToCraft" });
        PATH_BINDINGS.put("appeng.client.gui.implementations.GuiCellRestriction", new String[] { "amountField", "typesField" });
    }

    private static final class StaticBinding {
        final String screenClassName;
        final String holderClassName;
        final String[] paths;

        StaticBinding(String screenClassName, String holderClassName, String[] paths) {
            this.screenClassName = screenClassName;
            this.holderClassName = holderClassName;
            this.paths = paths;
        }
    }

    /** Static (or static-singleton) text fields such as NEI's global search box. */
    private static final List<StaticBinding> STATIC_BINDINGS = new ArrayList<StaticBinding>(Arrays.asList(
        new StaticBinding("net.minecraft.client.gui.inventory.GuiContainer", "codechicken.nei.LayoutManager", new String[] { "searchField", "quantity" }),
        new StaticBinding("codechicken.nei.recipe.GuiRecipe", "codechicken.nei.recipe.GuiRecipe", new String[] { "searchField" })));

    /** ModularUI 1's focused widget chain: ModularGui.context.cursor.focused */
    private static final String MODULAR_GUI_CLASS = "com.gtnewhorizons.modularui.common.internal.wrapper.ModularGui";
    private static final String[] MODULAR_TEXT_WIDGET_CLASSES = new String[] {
        "com.gtnewhorizons.modularui.common.widget.textfield.BaseTextFieldWidget",
        "com.gtnewhorizons.modularui.common.widget.textfield.TextFieldWidget",
        "com.gtnewhorizons.modularui.common.widget.textfield.NumericWidget",
        "com.gtnewhorizons.modularui.common.widget.textfield.TextEditorWidget" };

    /** Per-screen-class cache of direct GuiTextField-typed instance fields. */
    private static final Map<Class<?>, List<Field>> GUI_TEXT_FIELD_CACHE = new WeakHashMap<Class<?>, List<Field>>();
    private static final Map<Class<?>, String> FOCUS_METHOD_CACHE = new WeakHashMap<Class<?>, String>();
    private static final Set<Class<?>> NO_FOCUS_METHOD = new HashSet<Class<?>>();
    private static Class<?> guiTextFieldClass;
    private static boolean guiTextFieldClassResolved;

    private FocusDetector() {}

    static synchronized boolean hasFocusedTextInput(Object screen) {
        if (screen == null) {
            return false;
        }
        try {
            Class<?> screenClass = screen.getClass();

            for (String name : ALWAYS_ENABLED_SCREENS) {
                if (matchesClassName(screenClass, name)) {
                    return true;
                }
            }

            for (Map.Entry<String, String[]> entry : PATH_BINDINGS.entrySet()) {
                if (!matchesClassName(screenClass, entry.getKey())) {
                    continue;
                }
                for (String path : entry.getValue()) {
                    Object target = resolvePath(screen, path);
                    if (target != null && invokeFocus(target)) {
                        return true;
                    }
                }
            }

            for (StaticBinding binding : STATIC_BINDINGS) {
                if (!matchesClassName(screenClass, binding.screenClassName)) {
                    continue;
                }
                for (String path : binding.paths) {
                    Object target = resolveStaticPath(binding.holderClassName, path);
                    if (target != null && invokeFocus(target)) {
                        return true;
                    }
                }
            }

            if (matchesClassName(screenClass, MODULAR_GUI_CLASS)) {
                Object widget = resolvePath(screen, "context.cursor.focused");
                if (widget != null) {
                    Class<?> widgetClass = widget.getClass();
                    for (String name : MODULAR_TEXT_WIDGET_CLASSES) {
                        if (matchesClassName(widgetClass, name)) {
                            return true;
                        }
                    }
                }
            }

            for (Field field : getGuiTextFieldFields(screenClass)) {
                try {
                    Object value = field.get(screen);
                    if (value != null && invokeFocus(value)) {
                        return true;
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean matchesClassName(Class<?> cls, String wantedName) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            if (wantedName.equals(c.getName())) {
                return true;
            }
        }
        return false;
    }

    private static Field findField(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {}
        }
        return null;
    }

    private static Object resolvePath(Object root, String dottedPath) {
        Object current = root;
        for (String part : dottedPath.split("\\.")) {
            if (current == null) {
                return null;
            }
            Field field = findField(current.getClass(), part);
            if (field == null) {
                return null;
            }
            try {
                field.setAccessible(true);
                current = field.get(current);
            } catch (Throwable t) {
                return null;
            }
        }
        return current;
    }

    private static Object resolveStaticPath(String holderClassName, String dottedPath) {
        try {
            Class<?> holder = Class.forName(holderClassName, false, FocusDetector.class.getClassLoader());
            String[] parts = dottedPath.split("\\.");
            Field first = findField(holder, parts[0]);
            if (first == null) {
                return null;
            }
            first.setAccessible(true);
            Object current = first.get(null);
            for (int i = 1; i < parts.length && current != null; i++) {
                Field field = findField(current.getClass(), parts[i]);
                if (field == null) {
                    return null;
                }
                field.setAccessible(true);
                current = field.get(current);
            }
            return current;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean invokeFocus(Object target) {
        if (target == null) {
            return false;
        }
        try {
            Class<?> cls = target.getClass();
            String methodName = FOCUS_METHOD_CACHE.get(cls);
            if (methodName == null) {
                if (NO_FOCUS_METHOD.contains(cls)) {
                    return false;
                }
                for (String candidate : FOCUS_METHOD_NAMES) {
                    try {
                        Method method = cls.getMethod(candidate);
                        Class<?> returnType = method.getReturnType();
                        if (returnType == boolean.class || returnType == Boolean.class) {
                            methodName = candidate;
                            break;
                        }
                    } catch (NoSuchMethodException ignored) {}
                }
                if (methodName == null) {
                    NO_FOCUS_METHOD.add(cls);
                    return false;
                }
                FOCUS_METHOD_CACHE.put(cls, methodName);
            }
            Object result = cls.getMethod(methodName).invoke(target);
            return Boolean.TRUE.equals(result);
        } catch (Throwable t) {
            return false;
        }
    }

    private static List<Field> getGuiTextFieldFields(Class<?> screenClass) {
        List<Field> cached = GUI_TEXT_FIELD_CACHE.get(screenClass);
        if (cached != null) {
            return cached;
        }
        List<Field> result = new ArrayList<Field>();
        Class<?> base = resolveGuiTextFieldClass();
        if (base != null) {
            for (Class<?> c = screenClass; c != null && c != Object.class; c = c.getSuperclass()) {
                try {
                    for (Field field : c.getDeclaredFields()) {
                        if (Modifier.isStatic(field.getModifiers())) {
                            continue;
                        }
                        if (base.isAssignableFrom(field.getType())) {
                            field.setAccessible(true);
                            result.add(field);
                        }
                    }
                } catch (Throwable ignored) {}
            }
        }
        GUI_TEXT_FIELD_CACHE.put(screenClass, result);
        return result;
    }

    private static Class<?> resolveGuiTextFieldClass() {
        if (!guiTextFieldClassResolved) {
            guiTextFieldClassResolved = true;
            try {
                guiTextFieldClass = Class.forName("net.minecraft.client.gui.GuiTextField", false, FocusDetector.class.getClassLoader());
            } catch (Throwable t) {
                guiTextFieldClass = null;
            }
        }
        return guiTextFieldClass;
    }
}
