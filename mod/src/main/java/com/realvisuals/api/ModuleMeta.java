package com.realvisuals.api;

/** Описание внешнего (загруженного из jar) модуля. */
public final class ModuleMeta {
    public final boolean external;
    public final String author;
    public final String version;
    public final String fileName;

    private ModuleMeta(boolean external, String author, String version, String fileName) {
        this.external = external;
        this.author = author;
        this.version = version;
        this.fileName = fileName;
    }

    public static ModuleMeta builtin() {
        return new ModuleMeta(false, "Мухосранск клиент", "2.0.0", "");
    }

    public static ModuleMeta external(String author, String version, String fileName) {
        return new ModuleMeta(true, author == null ? "unknown" : author, version == null ? "?" : version, fileName);
    }
}
