package com.realvisuals.api;

public enum Category {
    HUD("HUD"),
    VISUALS("Visuals"),
    MARKS("Marks"),
    UTILITIES("Utilities"),
    HACK("Читы");

    public final String displayName;

    Category(String displayName) {
        this.displayName = displayName;
    }
}
