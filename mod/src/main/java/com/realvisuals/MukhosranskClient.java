package com.realvisuals;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.core.AdminConfig;
import com.realvisuals.core.BotBridge;
import com.realvisuals.core.ConfigManager;
import com.realvisuals.core.ExternalModuleLoader;
import com.realvisuals.core.LicenseRole;
import com.realvisuals.core.ModuleManager;
import com.realvisuals.core.ProxyManager;
import com.realvisuals.core.StreamerState;
import com.realvisuals.core.SkinManager;
import com.realvisuals.render.CosmeticsRenderer;
import com.realvisuals.gui.CatOverlay;
import com.realvisuals.gui.HackFx;
import com.realvisuals.modules.hack.HackModules;
import com.realvisuals.modules.hack.PlayerESPModule;
import com.realvisuals.modules.hud.ArmorHUDModule;
import com.realvisuals.modules.hud.ArrayListModule;
import com.realvisuals.modules.hud.ClockModule;
import com.realvisuals.modules.hud.CompassModule;
import com.realvisuals.modules.hud.FPSGraphModule;
import com.realvisuals.modules.hud.KeystrokesModule;
import com.realvisuals.modules.hud.MemoryHUDModule;
import com.realvisuals.modules.hud.NotificationsModule;
import com.realvisuals.modules.hud.PotionHUDModule;
import com.realvisuals.modules.hud.TargetHUDModule;
import com.realvisuals.modules.hud.WatermarkModule;
import com.realvisuals.modules.marks.CooldownsModule;
import com.realvisuals.modules.marks.EventModule;
import com.realvisuals.modules.marks.PlayerTrackerModule;
import com.realvisuals.modules.utilities.CoordinatesModule;
import com.realvisuals.modules.utilities.FpsPingModule;
import com.realvisuals.modules.utilities.ItemCounterModule;
import com.realvisuals.modules.utilities.MaxOptimizationModule;
import com.realvisuals.modules.visuals.CrosshairModule;
import com.realvisuals.modules.visuals.F3SpooferModule;
import com.realvisuals.modules.visuals.FovModule;
import com.realvisuals.modules.visuals.FullbrightModule;
import com.realvisuals.modules.visuals.HitboxesModule;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.IdentityHashMap;
import java.util.Map;

public class MukhosranskClient implements ClientModInitializer {
    public static final String MOD_ID = "realvisuals"; // технический id сохранён для совместимости конфигов
    public static final String CLIENT_NAME = "Мухосранск клиент";
    public static final Logger LOGGER = LoggerFactory.getLogger("Mukhosransk");

    private static KeyBinding openMenuKey;
    private static KeyBinding panicKey;
    /** Состояние клавиш, привязанных к модулям (для срабатывания по нажатию, а не по удержанию). */
    private static final Map<Module, Boolean> KEY_DOWN = new IdentityHashMap<>();

    @Override
    public void onInitializeClient() {
        // 1. Встроенные модули
        // HUD
        ModuleManager.register(new WatermarkModule());
        ModuleManager.register(new ArrayListModule());
        ModuleManager.register(new KeystrokesModule());
        ModuleManager.register(new NotificationsModule());
        ModuleManager.register(new ClockModule());
        ModuleManager.register(new PotionHUDModule());
        ModuleManager.register(new ArmorHUDModule());
        ModuleManager.register(new TargetHUDModule());
        ModuleManager.register(new FPSGraphModule());
        ModuleManager.register(new MemoryHUDModule());
        ModuleManager.register(new CompassModule());
        // Visuals
        ModuleManager.register(new CrosshairModule());
        ModuleManager.register(new F3SpooferModule());
        ModuleManager.register(new FullbrightModule());
        ModuleManager.register(new FovModule());
        ModuleManager.register(new HitboxesModule());
        // Marks
        ModuleManager.register(new CooldownsModule());
        ModuleManager.register(new EventModule());
        ModuleManager.register(new PlayerTrackerModule());
        // Utilities
        ModuleManager.register(new CoordinatesModule());
        ModuleManager.register(new FpsPingModule());
        ModuleManager.register(new ItemCounterModule());
        ModuleManager.register(new MaxOptimizationModule());
        // Чит-функции (видны только в скрытом режиме)
        ModuleManager.register(new HackModules.KillAura());
        ModuleManager.register(new HackModules.TriggerBot());
        ModuleManager.register(new HackModules.AutoSprint());
        ModuleManager.register(new HackModules.Nuker());
        ModuleManager.register(new HackModules.AntiAFK());
        ModuleManager.register(new HackModules.HitboxExpand());
        ModuleManager.register(new HackModules.XRay());
        ModuleManager.register(new PlayerESPModule());

        // 2. Конфиг и внешние кастомные модули из config/mukhosransk/modules/*.jar
        ConfigManager.init();
        LicenseRole.enforce();
        SkinManager.init();
        ExternalModuleLoader.reload();
        ProxyManager.onClientInit();
        HackFx.init(AdminConfig.hackMode);
        if (AdminConfig.catOverlay) CatOverlay.show();

        // 2.1. Админ-режим и косметика (если были включены в конфиге)
        if (AdminConfig.adminMode || AdminConfig.hackMode) {
            BotBridge.start();
        }
        CosmeticsRenderer.register();

        // 3. Клавиша открытия меню — правый Shift
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
        openMenuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.realvisuals.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));
        panicKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.realvisuals.panic", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F9, category));

        // 4. Тик: открытие меню, паника стримера, опрос модулей, уведомления
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (panicKey.wasPressed()) {
                if (AdminConfig.streamerMode) {
                    StreamerState.togglePanic();
                }
            }
            while (openMenuKey.wasPressed()) {
                if (!StreamerState.isPanic() && client.player != null && client.currentScreen == null) {
                    ModuleManager.openMenu(client);
                }
            }
            handleModuleKeys(client);
            SkinManager.tick(client);
            ModuleManager.tick(client);
        });

        // 5. HUD-рендер всех включённых модулей (элемент добавляется последним — поверх ванильного HUD)
        HudElementRegistry.addLast(Identifier.of(MOD_ID, "hud"),
                (context, tickCounter) -> ModuleManager.renderHud(context));

        // 6. Скрываем ванильный прицел, когда включён кастомный Crosshair
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original ->
                (context, tickCounter) -> {
                    if (!CrosshairModule.active()) {
                        original.render(context, tickCounter);
                    }
                });

        LOGGER.info("[Мухосранск клиент] Клиент загружен: {} модулей", ModuleManager.all().size());
    }

    /** Переключение модулей по привязанным клавишам (только при закрытых экранах, по нажатию). */
    private static void handleModuleKeys(MinecraftClient client) {
        if (client == null || client.getWindow() == null) return;
        long handle = client.getWindow().getHandle();
        boolean canToggle = client.currentScreen == null && client.player != null && !StreamerState.isPanic();
        for (Module m : ModuleManager.all()) {
            int key = m.keybind();
            if (key < 0) {
                KEY_DOWN.remove(m);
                continue;
            }
            boolean down = GLFW.glfwGetKey(handle, key) == GLFW.GLFW_PRESS;
            boolean was = Boolean.TRUE.equals(KEY_DOWN.get(m));
            if (down && !was && canToggle) {
                if (m.category() != Category.HACK || AdminConfig.hackMode) {
                    m.toggle();
                }
            }
            KEY_DOWN.put(m, down);
        }
    }
}
