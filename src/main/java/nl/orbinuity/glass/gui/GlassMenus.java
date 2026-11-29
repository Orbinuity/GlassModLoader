package nl.orbinuity.glass.gui;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import nl.orbinuity.glass.GlassBootstrap;
import nl.orbinuity.glass.GlassMod;
import org.jspecify.annotations.Nullable;

public final class GlassMenus {
    private static final StackWalker STACK_WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    private static final List<LayoutHook<?>> LAYOUT_HOOKS = new CopyOnWriteArrayList<>();
    private static final List<InitHook<?>> INIT_HOOKS = new CopyOnWriteArrayList<>();
    private static final List<ModButtonEntry<?>> MOD_BUTTONS = new CopyOnWriteArrayList<>();
    private static final List<WidgetIconOverride> WIDGET_ICONS = new CopyOnWriteArrayList<>();
    private static final List<WidgetTextOverride> WIDGET_TEXTS = new CopyOnWriteArrayList<>();
    private static final Map<Class<? extends Screen>, Boolean> EDITABLE_OVERRIDES = new ConcurrentHashMap<>();

    private static final Map<Screen, Boolean> MANUAL_LAYOUT_SCREENS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Screen, Button> EDIT_BUTTONS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Screen, MenuLayout<?>> ACTIVE_LAYOUTS = Collections.synchronizedMap(new WeakHashMap<>());

    private static volatile boolean editButtonEnabled = true;
    private static volatile boolean suppressRefresh = false;

    private GlassMenus() {
    }

    private record LayoutHook<S extends Screen>(
            Class<S> screenClass,
            Consumer<MenuLayout<S>> hook,
            String modId,
            String modName
    ) {
        @SuppressWarnings("unchecked")
        boolean tryApply(MenuLayout<?> layout) {
            if (this.screenClass.isInstance(layout.screen)) {
                this.hook.accept((MenuLayout<S>) layout);
                return true;
            }
            return false;
        }
    }

    private record InitHook<S extends Screen>(Class<S> screenClass, Consumer<S> hook) {
        void tryApply(Screen screen) {
            if (this.screenClass.isInstance(screen)) {
                this.hook.accept(this.screenClass.cast(screen));
            }
        }
    }

    private record ModButtonEntry<S extends Screen>(
            Class<S> screenClass,
            String fullWidgetId,
            Function<S, AbstractWidget> factory,
            String modName
    ) {
        void tryRegister(MenuLayout<?> layout) {
            if (this.screenClass.isInstance(layout.screen)) {
                S typedScreen = this.screenClass.cast(layout.screen);
                AbstractWidget widget = this.factory.apply(typedScreen);
                if (widget != null) {
                    layout.registerModPaletteWidget(this.fullWidgetId, widget, this.modName);
                }
            }
        }
    }

    private record WidgetIconOverride(
            Class<? extends Screen> screenClass,
            String widgetId,
            @Nullable String callerModId,
            MenuLayout.IconSpec icon
    ) {}

    private record WidgetTextOverride(
            Class<? extends Screen> screenClass,
            String widgetId,
            @Nullable String callerModId,
            Component text
    ) {}

    public static boolean isEditButtonEnabled() {
        return editButtonEnabled;
    }

    public static void setEditButtonEnabled(boolean enabled) {
        if (editButtonEnabled != enabled) {
            editButtonEnabled = enabled;
            refreshScreens(Screen.class);
        }
    }

    public static <S extends Screen> Runnable registerModButton(
            Class<S> screenClass,
            String widgetId,
            Function<S, AbstractWidget> factory
    ) {
        GlassMod mod = requireGlassMod(STACK_WALKER.getCallerClass());
        String fullId = Identifier.fromNamespaceAndPath(mod.modId(), widgetId).toString();
        ModButtonEntry<S> entry = new ModButtonEntry<>(screenClass, fullId, factory, resolveModDisplayName(mod));

        MOD_BUTTONS.removeIf(e -> e.screenClass.equals(screenClass) && e.fullWidgetId.equals(fullId));
        MOD_BUTTONS.add(entry);
        refreshScreens(screenClass);

        return () -> {
            if (MOD_BUTTONS.remove(entry)) {
                refreshScreens(screenClass);
            }
        };
    }

    public static <S extends Screen> Runnable registerLayoutHook(Class<S> screenClass, Consumer<MenuLayout<S>> hook) {
        GlassMod mod = requireGlassMod(STACK_WALKER.getCallerClass());
        LayoutHook<S> entry = new LayoutHook<>(screenClass, hook, mod.modId(), resolveModDisplayName(mod));
        LAYOUT_HOOKS.add(entry);
        refreshScreens(screenClass);

        return () -> {
            if (LAYOUT_HOOKS.remove(entry)) {
                refreshScreens(screenClass);
            }
        };
    }

    public static <S extends Screen> void registerInitHook(Class<S> screenClass, Consumer<S> hook) {
        INIT_HOOKS.add(new InitHook<>(screenClass, hook));
    }

    public static void setEditable(Class<? extends Screen> screenClass, boolean editable) {
        EDITABLE_OVERRIDES.put(screenClass, editable);
    }

    public static void setWidgetIcon(String widgetId, Identifier sprite) {
        setWidgetIconInternal(Screen.class, widgetId, detectOptionalModId(STACK_WALKER.getCallerClass()), sprite, 16, 16);
    }

    public static void setWidgetIcon(String widgetId, Identifier sprite, int spriteWidth, int spriteHeight) {
        setWidgetIconInternal(Screen.class, widgetId, detectOptionalModId(STACK_WALKER.getCallerClass()), sprite, spriteWidth, spriteHeight);
    }

    public static void setWidgetIcon(Class<? extends Screen> screenClass, String widgetId, Identifier sprite) {
        setWidgetIconInternal(screenClass, widgetId, detectOptionalModId(STACK_WALKER.getCallerClass()), sprite, 16, 16);
    }

    public static void setWidgetIcon(
            Class<? extends Screen> screenClass,
            String widgetId,
            Identifier sprite,
            int spriteWidth,
            int spriteHeight
    ) {
        setWidgetIconInternal(screenClass, widgetId, detectOptionalModId(STACK_WALKER.getCallerClass()), sprite, spriteWidth, spriteHeight);
    }

    private static void setWidgetIconInternal(
            Class<? extends Screen> screenClass,
            String widgetId,
            @Nullable String modId,
            Identifier sprite,
            int spriteWidth,
            int spriteHeight
    ) {
        WIDGET_ICONS.removeIf(e -> e.screenClass.equals(screenClass) && e.widgetId.equals(widgetId));
        WIDGET_ICONS.add(new WidgetIconOverride(screenClass, widgetId, modId, new MenuLayout.IconSpec(sprite, spriteWidth, spriteHeight)));
        refreshScreens(screenClass);
    }

    public static void setWidgetText(String widgetId, Component text) {
        setWidgetTextInternal(Screen.class, widgetId, detectOptionalModId(STACK_WALKER.getCallerClass()), text);
    }

    public static void setWidgetText(Class<? extends Screen> screenClass, String widgetId, Component text) {
        setWidgetTextInternal(screenClass, widgetId, detectOptionalModId(STACK_WALKER.getCallerClass()), text);
    }

    private static void setWidgetTextInternal(
            Class<? extends Screen> screenClass,
            String widgetId,
            @Nullable String modId,
            Component text
    ) {
        WIDGET_TEXTS.removeIf(e -> e.screenClass.equals(screenClass) && e.widgetId.equals(widgetId));
        WIDGET_TEXTS.add(new WidgetTextOverride(screenClass, widgetId, modId, text));
        refreshScreens(screenClass);
    }

    public static void refreshScreens(Class<? extends Screen> screenClass) {
        if (suppressRefresh) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) {
            mc.execute(() -> AutoMenuSupport.refreshMatching(screenClass));
        }
    }

    public static void refreshScreen(@Nullable Screen screen) {
        if (screen == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) {
            mc.execute(() -> {
                if (AutoMenuSupport.hasState(screen)) {
                    AutoMenuSupport.refresh(screen);
                } else {
                    screen.rebuildScreenWidgets();
                }
            });
        }
    }

    static @Nullable Boolean getEditableOverride(Class<? extends Screen> screenClass) {
        return EDITABLE_OVERRIDES.get(screenClass);
    }

    static boolean hasModButtonsFor(Screen screen) {
        for (ModButtonEntry<?> entry : MOD_BUTTONS) {
            if (entry.screenClass.isInstance(screen)) {
                return true;
            }
        }
        return false;
    }

    static void registerModPaletteButtons(MenuLayout<?> layout) {
        for (ModButtonEntry<?> entry : MOD_BUTTONS) {
            entry.tryRegister(layout);
        }
    }

    static boolean fireLayoutHooksOnly(MenuLayout<?> layout) {
        boolean ranAny = false;
        for (LayoutHook<?> hook : LAYOUT_HOOKS) {
            Set<AbstractWidget> before = layout.collectAllWidgets();
            layout.setActiveMod(hook.modId, hook.modName);
            try {
                if (hook.tryApply(layout)) {
                    ranAny = true;
                    layout.markNewWidgetsAsMod(before, hook.modId, hook.modName);
                }
            } finally {
                layout.clearActiveMod();
            }
        }
        return ranAny;
    }

    static void applyPresentationOverrides(MenuLayout<?> layout) {
        for (WidgetIconOverride override : WIDGET_ICONS) {
            if (!override.screenClass.isInstance(layout.screen)) continue;
            layout.setWidgetIcon(override.widgetId, override.icon.sprite(), override.icon.width(), override.icon.height());
            if (override.callerModId != null && !override.widgetId.contains(":")) {
                layout.setWidgetIcon(
                        override.callerModId + ":" + override.widgetId,
                        override.icon.sprite(),
                        override.icon.width(),
                        override.icon.height()
                );
            }
        }
        for (WidgetTextOverride override : WIDGET_TEXTS) {
            if (!override.screenClass.isInstance(layout.screen)) continue;
            layout.setWidgetText(override.widgetId, override.text);
            if (override.callerModId != null && !override.widgetId.contains(":")) {
                layout.setWidgetText(override.callerModId + ":" + override.widgetId, override.text);
            }
        }
    }

    static void registerEditButton(Screen screen, Button editButton) {
        EDIT_BUTTONS.put(screen, editButton);
    }

    static @Nullable Button removeEditButton(Screen screen) {
        return EDIT_BUTTONS.remove(screen);
    }

    static boolean isEditButton(AbstractWidget widget) {
        return EDIT_BUTTONS.containsValue(widget);
    }

    static void registerActiveLayout(Screen screen, MenuLayout<?> layout) {
        ACTIVE_LAYOUTS.put(screen, layout);
    }

    static void returnFromEditor(Screen parent, Minecraft minecraft) {
        boolean isAuto = AutoMenuSupport.hasState(parent);
        if (isAuto) {
            AutoMenuSupport.prepareForReturn(parent);
        }
        minecraft.gui.setScreen(parent);
        if (!isAuto) {
            parent.rebuildScreenWidgets();
        }
    }

    public static <S extends Screen> void prepareLayout(MenuLayout<S> layout) {
        MANUAL_LAYOUT_SCREENS.put(layout.screen, Boolean.TRUE);
        registerModPaletteButtons(layout);
        fireLayoutHooksOnly(layout);
        layout.finalizeAndApplyUserConfig();
    }

    public static void fireInitHooks(Screen screen) {
        for (InitHook<?> hook : INIT_HOOKS) {
            hook.tryApply(screen);
        }

        if (MANUAL_LAYOUT_SCREENS.remove(screen) == null) {
            AutoMenuSupport.attach(screen);
        }
    }

    public static void afterReposition(Screen screen) {
        Button editButton = EDIT_BUTTONS.get(screen);
        if (editButton != null) {
            editButton.setPosition(screen.width - 40, 4);
        }
        AutoMenuSupport.onAfterReposition(screen);
    }

    public static void beforeRender(Screen screen) {
        MenuLayout<?> layout = ACTIVE_LAYOUTS.get(screen);
        if (layout != null) {
            layout.syncActiveProxies();
        }
    }

    private static @Nullable GlassMod findGlassMod(Class<?> callerClass) {
        GlassMod direct = callerClass.getAnnotation(GlassMod.class);
        if (direct != null) {
            return direct;
        }

        GlassMod fromStack = STACK_WALKER.walk(frames -> frames
                .map(StackWalker.StackFrame::getDeclaringClass)
                .map(c -> c.getAnnotation(GlassMod.class))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null));
        if (fromStack != null) {
            return fromStack;
        }

        String callerPkg = callerClass.getPackageName();
        GlassMod bestMatch = null;
        int bestPkgLen = -1;
        for (Map.Entry<Class<?>, GlassMod> entry : GlassBootstrap.glassMods.entrySet()) {
            String modPkg = entry.getKey().getPackageName();
            if (!modPkg.isEmpty() && (callerPkg.equals(modPkg) || callerPkg.startsWith(modPkg + "."))) {
                if (modPkg.length() > bestPkgLen) {
                    bestPkgLen = modPkg.length();
                    bestMatch = entry.getValue();
                }
            }
        }
        return bestMatch;
    }

    private static GlassMod requireGlassMod(Class<?> callerClass) {
        GlassMod annotation = findGlassMod(callerClass);
        if (annotation == null) {
            throw new IllegalStateException(
                    "Could not resolve @GlassMod for caller " + callerClass.getName()
            );
        }
        return annotation;
    }

    private static @Nullable String detectOptionalModId(Class<?> callerClass) {
        GlassMod ann = findGlassMod(callerClass);
        return ann != null ? ann.modId() : null;
    }

    private static String resolveModDisplayName(GlassMod mod) {
        return (mod.modName() != null && !mod.modName().isBlank()) ? mod.modName() : mod.modId();
    }

    public static void setSuppressRefresh(boolean suppress) {
        suppressRefresh = suppress;
    }

    public static void clearModRegistrations() {
        LAYOUT_HOOKS.clear();
        INIT_HOOKS.clear();
        MOD_BUTTONS.clear();
        WIDGET_ICONS.clear();
        WIDGET_TEXTS.clear();
        EDITABLE_OVERRIDES.clear();
    }
}