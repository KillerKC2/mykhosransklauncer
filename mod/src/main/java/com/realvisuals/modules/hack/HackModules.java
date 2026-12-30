package com.realvisuals.modules.hack;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.SliderSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/** Встроенные чит-функции (категория «Читы», видна только в чит-режиме). */
public final class HackModules {
    private HackModules() {
    }

    public static class KillAura extends Module {
        private final SliderSetting range = addSlider("range", "Радиус", 4.2, 2.0, 6.0, 0.1);
        private final BooleanSetting playersOnly = addBoolean("players", "Только игроки", false);
        private final BooleanSetting rotate = addBoolean("rotate", "Поворот камеры", true);
        private final SliderSetting turnSpeed = addSlider("turnSpeed", "Скорость поворота", 6.0, 1.0, 30.0, 0.5, " °/т");
        private final SliderSetting smooth = addSlider("smooth", "Плавность", 65.0, 0.0, 100.0, 5.0, "%");
        private final SliderSetting aimHeight = addSlider("aimHeight", "Высота прицела", 0.6, 0.2, 0.9, 0.05);
        private final SliderSetting jitter = addSlider("jitter", "Микродрожание", 0.35, 0.0, 2.0, 0.05, "°");
        private final SliderSetting aimTolerance = addSlider("aimTolerance", "Допуск наведения", 8.0, 2.0, 30.0, 1.0, "°");
        private final SliderSetting attackDelay = addSlider("attackDelay", "Случайная пауза", 1.0, 0.0, 6.0, 1.0, " т");
        private int attackDelayTicks = 0;

        public KillAura() {
            super("killaura", "KillAura", "Плавно наводится и бьёт ближайших врагов в радиусе", Category.HACK);
        }

        @Override
        public void onEnable() {
            attackDelayTicks = 0;
        }

        @Override
        public void onDisable() {
            attackDelayTicks = 0;
        }

        private static float wrapDeg(float deg) {
            deg %= 360f;
            if (deg >= 180f) deg -= 360f;
            if (deg < -180f) deg += 360f;
            return deg;
        }

        private static float clampAbs(float value, float maxAbs) {
            return Math.max(-maxAbs, Math.min(maxAbs, value));
        }

        private static float clampPitch(float pitch) {
            return Math.max(-90f, Math.min(90f, pitch));
        }

        @Override
        public void onTick(MinecraftClient mc) {
            if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.currentScreen != null) return;
            if (attackDelayTicks > 0) attackDelayTicks--;

            double r = range.value();
            double best = r * r;
            LivingEntity target = null;
            Box box = mc.player.getBoundingBox().expand(r);
            for (Entity e : mc.world.getOtherEntities(mc.player, box)) {
                if (!(e instanceof LivingEntity le) || le == mc.player || !le.isAlive()) continue;
                if (playersOnly.value() && !(le instanceof PlayerEntity)) continue;
                if (le instanceof PlayerEntity pe && (pe.isCreative() || pe.isSpectator())) continue;
                double d = e.squaredDistanceTo(mc.player);
                if (d <= best) {
                    best = d;
                    target = le;
                }
            }
            if (target == null) return;

            double aimError = 0.0;
            if (rotate.value()) {
                Vec3d d = new Vec3d(target.getX(), target.getY() + target.getHeight() * aimHeight.value(), target.getZ())
                        .subtract(mc.player.getEyePos());
                double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
                float targetYaw = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
                float targetPitch = (float) (-Math.toDegrees(Math.atan2(d.y, Math.max(horiz, 0.0001))));

                double j = jitter.value();
                if (j > 0.001) {
                    targetYaw += (float) ((Math.random() - 0.5) * 2.0 * j);
                    targetPitch += (float) ((Math.random() - 0.5) * 1.4 * j);
                }
                targetPitch = clampPitch(targetPitch);

                float curYaw = mc.player.getYaw();
                float curPitch = mc.player.getPitch();
                float deltaYaw = wrapDeg(targetYaw - curYaw);
                float deltaPitch = targetPitch - curPitch;
                aimError = Math.max(Math.abs(deltaYaw), Math.abs(deltaPitch));

                float smoothPercent = smooth.value().floatValue() / 100.0f;
                float maxStep = turnSpeed.value().floatValue() * (1.0f - 0.55f * smoothPercent);
                float ease = 0.06f + (1.0f - smoothPercent) * 0.49f;
                float stepYaw = clampAbs(deltaYaw * ease, maxStep);
                float stepPitch = clampAbs(deltaPitch * ease, maxStep);
                mc.player.setYaw(curYaw + stepYaw);
                mc.player.setPitch(clampPitch(curPitch + stepPitch));
            }

            if (attackDelayTicks > 0) return;
            if (mc.player.getAttackCooldownProgress(0.0f) < 0.9f) return;
            if (rotate.value() && aimError > aimTolerance.value()) return;

            mc.interactionManager.attackEntity(mc.player, target);
            mc.player.swingHand(Hand.MAIN_HAND);
            int maxDelay = (int) Math.round(attackDelay.value());
            attackDelayTicks = maxDelay > 0 ? (int) (Math.random() * (maxDelay + 1)) : 0;
        }
    }

    public static class TriggerBot extends Module {
        private final BooleanSetting playersOnly = addBoolean("players", "Только игроки", false);

        public TriggerBot() {
            super("triggerbot", "TriggerBot", "Бьёт сущность под прицелом", Category.HACK);
        }

        @Override
        public void onTick(MinecraftClient mc) {
            if (mc.player == null || mc.interactionManager == null || mc.currentScreen != null) return;
            if (mc.player.getAttackCooldownProgress(0.0f) < 0.95f) return;
            if (mc.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity le
                    && le != mc.player && le.isAlive()
                    && (!playersOnly.value() || le instanceof PlayerEntity)) {
                mc.interactionManager.attackEntity(mc.player, le);
                mc.player.swingHand(Hand.MAIN_HAND);
            }
        }
    }

    public static class AutoSprint extends Module {
        public AutoSprint() {
            super("autosprint", "AutoSprint", "Автоматически включает бег при движении вперёд", Category.HACK);
        }

        @Override
        public void onTick(MinecraftClient mc) {
            if (mc.player == null || mc.options == null || mc.currentScreen != null) return;
            if (mc.options.forwardKey.isPressed() && !mc.player.isSneaking()) {
                mc.player.setSprinting(true);
            }
        }
    }

    public static class Nuker extends Module {
        private final SliderSetting radius = addSlider("radius", "Радиус", 2.5, 1.0, 4.5, 0.5);
        private final SliderSetting bpt = addSlider("bpt", "Блоков за тик", 2.0, 1.0, 6.0, 1.0);

        public Nuker() {
            super("nuker", "Nuker", "Ломает блоки вокруг игрока", Category.HACK);
        }

        @Override
        public void onTick(MinecraftClient mc) {
            if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.currentScreen != null) return;
            int r = (int) Math.ceil(radius.value());
            int done = 0;
            int max = (int) Math.max(1, bpt.value());
            BlockPos o = mc.player.getBlockPos();
            outer:
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (done >= max) break outer;
                        BlockPos p = o.add(dx, dy, dz);
                        if (mc.world.getBlockState(p).isAir()) continue;
                        if (mc.world.getBlockState(p).getHardness(mc.world, p) < 0) continue;
                        if (mc.interactionManager.updateBlockBreakingProgress(p, Direction.UP)) done++;
                    }
                }
            }
        }
    }

    /** Увеличение хитбокса сущностей (для прицела и атаки); работает через HitboxExpandMixin (Entity.getBoundingBox). */
    public static class HitboxExpand extends Module {
        private static HitboxExpand instance;
        private final SliderSetting expand = addSlider("expand", "Расширение хитбокса", 0.5, 0.1, 2.0, 0.05);
        private final BooleanSetting players = addBoolean("players", "Игроки", true);
        private final BooleanSetting mobs = addBoolean("mobs", "Мобы", true);

        public HitboxExpand() {
            super("hitbox", "Hitbox Expand", "Увеличивает хитбокс сущностей (прицел и атака) — настраиваемо", Category.HACK);
            instance = this;
        }

        /** @return расширенный бокс или null, если модуль выключен / сущность не подходит */
        public static Box modify(Entity entity, Box box) {
            HitboxExpand m = instance;
            if (m == null || !m.isEnabled() || entity == null || box == null) return null;
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.player == null || entity == mc.player) return null;
            if (!(entity instanceof LivingEntity le) || !le.isAlive()) return null;
            if (le instanceof PlayerEntity) {
                if (!m.players.value()) return null;
            } else if (!m.mobs.value()) {
                return null;
            }
            double e = m.expand.value();
            if (e <= 0.001) return null;
            return box.expand(e);
        }

        /** Доп. дальность атаки (м), синхронная с расширением хитбокса (клиентский raycast и проверка doAttack). */
        public static float reachBonus() {
            HitboxExpand m = instance;
            if (m == null || !m.isEnabled()) return 0f;
            double e = m.expand.value();
            return e > 0.001 ? (float) e : 0f;
        }
    }

    /** XRay: скрывает все блоки/жидкости, кроме выбранных руд и сундуков; перестраивает мир при переключении. */
    public static class XRay extends Module {
        private static XRay instance;
        private static java.lang.reflect.Field GAMMA_FIELD;

        private final BooleanSetting diamonds = addBoolean("diamonds", "Алмазы", true);
        private final BooleanSetting ores = addBoolean("ores", "Остальные руды", true);
        private final BooleanSetting debris = addBoolean("debris", "Древние обломки", true);
        private final BooleanSetting containers = addBoolean("containers", "Сундуки и спавнеры", false);
        private final BooleanSetting brightness = addBoolean("brightness", "Подсветка (яркость)", true);

        private int lastSig = -1;
        private Double originalGamma;

        public XRay() {
            super("xray", "XRay", "Скрывает все блоки, кроме выбранных руд/сундуков", Category.HACK);
            instance = this;
        }

        public static boolean active() {
            return instance != null && instance.isEnabled();
        }

        private int signature() {
            return (diamonds.value() ? 1 : 0) | (ores.value() ? 2 : 0) | (debris.value() ? 4 : 0)
                    | (containers.value() ? 8 : 0) | (brightness.value() ? 16 : 0);
        }

        private static boolean isDiamond(Block b) {
            return b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE;
        }

        private static boolean isOtherOre(Block b) {
            return b == Blocks.COAL_ORE || b == Blocks.DEEPSLATE_COAL_ORE
                    || b == Blocks.IRON_ORE || b == Blocks.DEEPSLATE_IRON_ORE
                    || b == Blocks.COPPER_ORE || b == Blocks.DEEPSLATE_COPPER_ORE
                    || b == Blocks.GOLD_ORE || b == Blocks.DEEPSLATE_GOLD_ORE
                    || b == Blocks.REDSTONE_ORE || b == Blocks.DEEPSLATE_REDSTONE_ORE
                    || b == Blocks.LAPIS_ORE || b == Blocks.DEEPSLATE_LAPIS_ORE
                    || b == Blocks.EMERALD_ORE || b == Blocks.DEEPSLATE_EMERALD_ORE
                    || b == Blocks.NETHER_GOLD_ORE || b == Blocks.NETHER_QUARTZ_ORE;
        }

        private static boolean isContainer(Block b) {
            if (b == Blocks.CHEST || b == Blocks.TRAPPED_CHEST || b == Blocks.ENDER_CHEST
                    || b == Blocks.BARREL || b == Blocks.SPAWNER || b == Blocks.SHULKER_BOX) {
                return true;
            }
            try {
                String key = b.getTranslationKey();
                return key != null && key.contains("shulker_box");
            } catch (Throwable ignored) {
                return false;
            }
        }

        /** true — блок видим при включённом XRay; false — скрыть. */
        public static boolean visible(BlockState state) {
            XRay m = instance;
            if (m == null || !m.isEnabled() || state == null) return true;
            Block b = state.getBlock();
            if (m.diamonds.value() && isDiamond(b)) return true;
            if (m.ores.value() && isOtherOre(b)) return true;
            if (m.debris.value() && b == Blocks.ANCIENT_DEBRIS) return true;
            if (m.containers.value() && isContainer(b)) return true;
            return false;
        }

        private static java.lang.reflect.Field gammaField() {
            if (GAMMA_FIELD == null) {
                for (java.lang.reflect.Field f : SimpleOption.class.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())
                            || java.lang.reflect.Modifier.isFinal(f.getModifiers())) continue;
                    if (f.getType() == Object.class) {
                        try {
                            f.setAccessible(true);
                            GAMMA_FIELD = f;
                            break;
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
            return GAMMA_FIELD;
        }

        private void forceGamma(double val) {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.options == null) return;
            SimpleOption<Double> opt = mc.options.getGamma();
            try {
                java.lang.reflect.Field f = gammaField();
                if (f != null) f.set(opt, val);
                else opt.setValue(val);
            } catch (Exception ignored) {
            }
        }

        private void applyBrightness() {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.options == null) return;
            if (originalGamma == null) originalGamma = mc.options.getGamma().getValue();
            if (brightness.value()) {
                if (originalGamma != null && Math.abs(mc.options.getGamma().getValue() - originalGamma) > 1e-6 && Math.abs(mc.options.getGamma().getValue() - 12.0) > 1e-6) {
                    // гамма изменена другим модулем (Fullbright) — запоминаем актуальное значение
                    originalGamma = mc.options.getGamma().getValue();
                }
                forceGamma(12.0);
            } else {
                restoreGamma();
            }
        }

        private void restoreGamma() {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.options == null || originalGamma == null) return;
            forceGamma(originalGamma);
            try {
                mc.options.getGamma().setValue(originalGamma);
            } catch (Exception ignored) {
            }
            originalGamma = null;
        }

        public static void refresh() {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.worldRenderer == null) return;
            mc.execute(() -> {
                MinecraftClient c = MinecraftClient.getInstance();
                if (c == null || c.worldRenderer == null) return;
                // scheduleTerrainUpdate() в 1.21.11 не перестраивает меши чанков — нужен полный reload()
                try {
                    c.worldRenderer.reload();
                } catch (Throwable t) {
                    c.worldRenderer.scheduleTerrainUpdate();
                }
            });
        }

        @Override
        public void onEnable() {
            lastSig = signature();
            applyBrightness();
            refresh();
        }

        @Override
        public void onDisable() {
            restoreGamma();
            refresh();
        }

        @Override
        public void onTick(MinecraftClient mc) {
            int sig = signature();
            if (sig != lastSig) {
                lastSig = sig;
                applyBrightness();
                refresh();
            } else if (brightness.value()) {
                applyBrightness();
            }
        }
    }

    public static class AntiAFK extends Module {
        private final SliderSetting interval = addSlider("interval", "Интервал (сек)", 8.0, 3.0, 30.0, 1.0);
        private long last = 0;
        private boolean jumping = false;

        public AntiAFK() {
            super("antiafk", "AntiAFK", "Прыжки и повороты, чтобы не кикнуло за AFK", Category.HACK);
        }

        @Override
        public void onTick(MinecraftClient mc) {
            if (mc.player == null || mc.options == null || mc.currentScreen != null) return;
            if (jumping) {
                jumping = false;
                if (mc.options.jumpKey != null) mc.options.jumpKey.setPressed(false);
                return;
            }
            long now = System.currentTimeMillis();
            if (now - last < (long) (interval.value() * 1000)) return;
            last = now;
            if (mc.options.jumpKey != null) mc.options.jumpKey.setPressed(true);
            jumping = true;
            mc.player.setYaw(mc.player.getYaw() + (Math.random() < 0.5 ? 6f : -6f));
        }

        @Override
        public void onDisable() {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.options != null && mc.options.jumpKey != null) mc.options.jumpKey.setPressed(false);
            jumping = false;
        }
    }
}
