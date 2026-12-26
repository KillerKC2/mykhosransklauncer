package com.realvisuals.modules.utilities;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.DropdownSetting;
import com.realvisuals.api.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.option.GraphicsMode;
import net.minecraft.particle.ParticlesMode;

/**
 * «Макс оптимизация»: реально меняет настройки игры (дальность прорисовки и симуляции,
 * частицы, графику, облака, тени сущностей, виньетку, дистанцию сущностей, лимит FPS)
 * и восстанавливает исходные значения при выключении модуля.
 */
public class MaxOptimizationModule extends Module {
    private final SliderSetting distance = addSlider("distance", "Дальность прорисовки", 6, 2, 16, 1);
    private final SliderSetting simDistance = addSlider("simdistance", "Дальность симуляции", 8, 5, 12, 1);
    private final SliderSetting maxFps = addSlider("maxfps", "Лимит FPS", 120, 30, 260, 10);
    private final DropdownSetting particles = addDropdown("particles", "Частицы", "Минимум", "Все", "Меньше", "Минимум");
    private final DropdownSetting graphics = addDropdown("graphics", "Графика", "Быстрая", "Быстрая", "Красивая");
    private final BooleanSetting cloudsOff = addBoolean("clouds", "Отключить облака", true);
    private final BooleanSetting shadowsOff = addBoolean("shadows", "Отключить тени сущностей", true);
    private final BooleanSetting vignetteOff = addBoolean("vignette", "Отключить виньетку", true);
    private final SliderSetting entityDist = addSlider("entitydist", "Дистанция сущностей", 0.5, 0.5, 1.0, 0.05, "x");
    private final ColorSetting accent = addColor("accent", "Цвет", 0xFF8A1F);

    private Integer origView, origSim, origFps;
    private Double origEntityDist;
    private GraphicsMode origGraphics;
    private ParticlesMode origParticles;
    private CloudRenderMode origClouds;
    private Boolean origShadows, origVignette;
    private boolean saved = false;

    public MaxOptimizationModule() {
        super("maxopt", "Макс оптимизация", "Реально снижает нагрузку: дальность, частицы, графика, тени, FPS", Category.UTILITIES);
    }

    private void saveOriginals(MinecraftClient mc) {
        if (mc.options == null || saved) return;
        var o = mc.options;
        origView = o.getViewDistance().getValue();
        origSim = o.getSimulationDistance().getValue();
        origFps = o.getMaxFps().getValue();
        origEntityDist = o.getEntityDistanceScaling().getValue();
        origGraphics = o.getPreset().getValue();
        origParticles = o.getParticles().getValue();
        origClouds = o.getCloudRenderMode().getValue();
        origShadows = o.getEntityShadows().getValue();
        origVignette = o.getVignette().getValue();
        saved = true;
    }

    private void restore(MinecraftClient mc) {
        if (mc.options == null || !saved) return;
        var o = mc.options;
        if (origView != null) o.getViewDistance().setValue(origView);
        if (origSim != null) o.getSimulationDistance().setValue(origSim);
        if (origFps != null) o.getMaxFps().setValue(origFps);
        if (origEntityDist != null) o.getEntityDistanceScaling().setValue(origEntityDist);
        if (origGraphics != null) o.getPreset().setValue(origGraphics);
        if (origParticles != null) o.getParticles().setValue(origParticles);
        if (origClouds != null) o.getCloudRenderMode().setValue(origClouds);
        if (origShadows != null) o.getEntityShadows().setValue(origShadows);
        if (origVignette != null) o.getVignette().setValue(origVignette);
        saved = false;
    }

    private void apply(MinecraftClient mc) {
        if (mc.options == null) return;
        var o = mc.options;
        int view = distance.value().intValue();
        if (!Integer.valueOf(view).equals(o.getViewDistance().getValue())) o.getViewDistance().setValue(view);
        int sim = simDistance.value().intValue();
        if (!Integer.valueOf(sim).equals(o.getSimulationDistance().getValue())) o.getSimulationDistance().setValue(sim);
        int fps = maxFps.value().intValue();
        if (!Integer.valueOf(fps).equals(o.getMaxFps().getValue())) o.getMaxFps().setValue(fps);
        double ed = entityDist.value();
        if (!Double.valueOf(ed).equals(o.getEntityDistanceScaling().getValue())) o.getEntityDistanceScaling().setValue(ed);

        ParticlesMode pm = switch (particles.value()) {
            case "Все" -> ParticlesMode.ALL;
            case "Меньше" -> ParticlesMode.DECREASED;
            default -> ParticlesMode.MINIMAL;
        };
        if (pm != o.getParticles().getValue()) o.getParticles().setValue(pm);

        GraphicsMode gm = graphics.value().equals("Красивая") ? GraphicsMode.FANCY : GraphicsMode.FAST;
        if (gm != o.getPreset().getValue()) o.getPreset().setValue(gm);

        if (cloudsOff.value() && o.getCloudRenderMode().getValue() != CloudRenderMode.OFF) {
            o.getCloudRenderMode().setValue(CloudRenderMode.OFF);
        }
        if (shadowsOff.value() && Boolean.TRUE.equals(o.getEntityShadows().getValue())) {
            o.getEntityShadows().setValue(false);
        }
        if (vignetteOff.value() && Boolean.TRUE.equals(o.getVignette().getValue())) {
            o.getVignette().setValue(false);
        }
    }

    @Override
    public void onEnable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        saveOriginals(mc);
        apply(mc);
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (!saved) saveOriginals(client);
        apply(client);
    }

    @Override
    public void onDisable() {
        restore(MinecraftClient.getInstance());
    }
}
