package com.realvisuals.modules.visuals;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Hitboxes: меняет ОРИГИНАЛЬНЫЕ хитбоксы Minecraft (которые включаются F3 + B).
 * Через Mixin в EntityHitboxDebugRenderer.drawHitbox подменяет отрисовку ванильной
 * рамки/точки на свои: цвет (RGB-палитра), толщина линий, расширение рамки, размер точки,
 * фильтр «игроки/мобы». Ванильная видимость F3+B сохраняется: если F3+B выключен — ничего не рисуется.
 */
public class HitboxesModule extends Module {
    private static HitboxesModule instance;

    private final ColorSetting color = addColor("color", "Цвет хитбокса", 0xFF8A1F);
    private final SliderSetting width = addSlider("width", "Толщина линий", 2.0, 1.0, 6.0, 0.5);
    private final SliderSetting pad = addSlider("pad", "Расширение рамки", 0.0, 0.0, 0.5, 0.05);
    private final BooleanSetting showPoint = addBoolean("point", "Точка центра", true);
    private final SliderSetting pointSize = addSlider("pointsize", "Размер точки", 4.0, 1.0, 10.0, 0.5);
    private final BooleanSetting players = addBoolean("players", "Игроки", true);
    private final BooleanSetting mobs = addBoolean("mobs", "Мобы", true);

    public HitboxesModule() {
        super("hitboxes", "Hitboxes", "Меняет ванильные хитбоксы F3+B: цвет, толщина, размер, точка", Category.VISUALS);
        instance = this;
    }

    public static HitboxesModule instance() {
        return instance;
    }

    /** Подходит ли сущность под фильтр модуля. */
    public boolean matches(Entity e) {
        if (e == null) return false;
        if (e instanceof PlayerEntity) return players.value();
        return e instanceof LivingEntity && mobs.value();
    }

    public int colorArgb() {
        return color.argb();
    }

    public float lineWidth() {
        return width.value().floatValue();
    }

    public double pad() {
        return pad.value();
    }

    public boolean showCenterPoint() {
        return showPoint.value();
    }

    public float centerPointSize() {
        return pointSize.value().floatValue();
    }
}
