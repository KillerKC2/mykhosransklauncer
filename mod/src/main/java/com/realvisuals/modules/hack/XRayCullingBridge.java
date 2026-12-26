package com.realvisuals.modules.hack;

/** Мост для миксинов XRay: безопасная проверка активности модуля без прямой зависимости от внутреннего класса. */
public final class XRayCullingBridge {
    private XRayCullingBridge() {
    }

    public static boolean xrayActive() {
        try {
            return HackModules.XRay.active();
        } catch (Throwable t) {
            return false;
        }
    }
}
