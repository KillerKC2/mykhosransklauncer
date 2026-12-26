package com.realvisuals.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.realvisuals.RealLyVisualsClient;
import com.realvisuals.api.Module;
import com.realvisuals.api.ModuleMeta;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Загрузчик кастомных модулей из config/realvisuals/modules/.
 *
 * Поддерживаются три формата:
 * 1) папка: module.json + .java исходники (компилируются на лету, нужен JDK/javac) и/или готовые .class;
 * 2) .zip / .jar архив: module.json + .java исходники (компилируются на лету) и/или готовые .class;
 * 3) .jar архив только с готовыми классами (старый формат).
 *
 * module.json: { "id": "...", "name": "...", "version": "...", "author": "...", "entry": "полное.Имя.Класса" }
 * Класс entry должен наследовать com.realvisuals.api.Module.
 */
public final class ExternalModuleLoader {
    public static final class LoadedModule {
        public final String fileName;
        public final String moduleId;
        public final String name;
        public final String version;
        public final String author;
        public final boolean ok;
        public final String message;

        LoadedModule(String fileName, String moduleId, String name, String version, String author, boolean ok, String message) {
            this.fileName = fileName;
            this.moduleId = moduleId;
            this.name = name;
            this.version = version;
            this.author = author;
            this.ok = ok;
            this.message = message;
        }
    }

    private static final List<LoadedModule> REPORT = new ArrayList<>();
    private static final List<URLClassLoader> LOADERS = new ArrayList<>();

    private ExternalModuleLoader() {
    }

    public static List<LoadedModule> report() {
        return new ArrayList<>(REPORT);
    }

    /** Закрывает classloader'ы внешних модулей: освобождает jar-файлы, чтобы их можно было переносить. */
    private static void closeLoaders() {
        for (URLClassLoader l : LOADERS) {
            try {
                l.close();
            } catch (Exception ignored) {
            }
        }
        LOADERS.clear();
    }

    /**
     * Отсоединяет внешний модуль от игры: сразу выгружает его из меню и клиента,
     * а его файл/папку переносит в modules/_disabled/ (файл остаётся на диске).
     * Возвращает true, если модуль был отсоединён.
     */
    public static synchronized boolean unload(String fileName) {
        if (fileName == null || fileName.isEmpty()) return false;
        Path dir = ConfigManager.modulesDir();
        Path src = dir.resolve(fileName).normalize();
        if (!src.startsWith(dir) || src.equals(dir) || !Files.exists(src)) return false;
        // сначала снимаем модули и закрываем jar'ы, иначе Windows не даст перенести файл
        ModuleManager.unregisterExternal();
        closeLoaders();
        try {
            Path disabled = dir.resolve("_disabled");
            Files.createDirectories(disabled);
            Path dst = disabled.resolve(fileName).normalize();
            deleteTree(dst);
            Files.move(src, dst);
        } catch (Exception e) {
            reload();
            return false;
        }
        reload();
        return true;
    }

    /** Перечитать папку модулей (старые внешние модули снимаются). */
    public static synchronized void reload() {
        ModuleManager.unregisterExternal();
        closeLoaders();
        REPORT.clear();
        Path dir = ConfigManager.modulesDir();
        try {
            Files.createDirectories(dir);
        } catch (Exception e) {
            addReport("", "-", "?", "?", "?", false, "Нет доступа к папке modules: " + e.getMessage());
            return;
        }
        List<Path> entries = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(p -> {
                        String n = p.getFileName().toString();
                        if (n.startsWith(".")) return false;
                        String low = n.toLowerCase(Locale.ROOT);
                        return Files.isDirectory(p) || low.endsWith(".jar") || low.endsWith(".zip");
                    })
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .forEach(entries::add);
        } catch (Exception e) {
            addReport("", "-", "?", "?", "?", false, "Ошибка чтения папки modules: " + e.getMessage());
            return;
        }

        for (Path entry : entries) {
            try {
                loadEntry(entry);
            } catch (Throwable t) {
                addReport(entry.getFileName().toString(), "-", entry.getFileName().toString(), "?", "?", false,
                        t.getClass().getSimpleName() + ": " + t.getMessage());
            }
        }
        if (!entries.isEmpty()) {
            RealLyVisualsClient.LOGGER.info("[Мухосранск клиент] Внешних модулей загружено: {} из {}",
                    REPORT.stream().filter(r -> r.ok).count(), entries.size());
        }
        ConfigManager.load();
    }

    private static void loadEntry(Path path) {
        String fileName = path.getFileName().toString();
        boolean isDir = Files.isDirectory(path);

        String metaText;
        String archivePrefix = "";
        List<String> sourceNames = new ArrayList<>();
        List<String> classNames = new ArrayList<>();
        boolean hasClasses = false;
        try {
            if (isDir) {
                Path mj = path.resolve("module.json");
                // module.json не обязателен: без него класс модуля ищется автоматически
                metaText = Files.isRegularFile(mj) ? stripBOM(Files.readString(mj, StandardCharsets.UTF_8)) : "{}";
                boolean[] clsFound = {false};
                try (Stream<Path> walk = Files.walk(path)) {
                    walk.filter(Files::isRegularFile).forEach(p -> {
                        String rel = path.relativize(p).toString().replace('\\', '/');
                        String low = rel.toLowerCase(Locale.ROOT);
                        if (low.endsWith(".java")) {
                            sourceNames.add(rel);
                        } else if (low.endsWith(".class")) {
                            clsFound[0] = true;
                            classNames.add(rel.substring(0, rel.length() - 6).replace('/', '.'));
                        }
                    });
                }
                hasClasses = clsFound[0];
            } else {
                // понятные ошибки для RAR/переименованных/битых архивов
                byte[] head = new byte[8];
                int hn;
                try (InputStream hs = Files.newInputStream(path)) {
                    hn = hs.read(head);
                }
                if (hn >= 4 && head[0] == 'R' && head[1] == 'a' && head[2] == 'r' && head[3] == '!') {
                    addReport(fileName, "-", fileName, "?", "?", false,
                            "Это RAR-архив, а не ZIP. Распакуйте его и положите папку с module.json в modules (или пересоздайте как настоящий ZIP: ПКМ → Отправить → Сжатая ZIP-папка)");
                    return;
                }
                if (hn < 2 || head[0] != 'P' || head[1] != 'K') {
                    addReport(fileName, "-", fileName, "?", "?", false,
                            "Файл не является ZIP/JAR-архивом (повреждён или просто переименован). Распакуйте папку в modules или создайте настоящий ZIP");
                    return;
                }
                try (ZipFile zf = new ZipFile(path.toFile())) {
                    ZipEntry entry = zf.getEntry("module.json");
                    if (entry == null) {
                        // module.json может лежать внутри папки(ок) архива — ищем самый «верхний»
                        String best = null;
                        var en0 = zf.entries();
                        while (en0.hasMoreElements()) {
                            ZipEntry ze = en0.nextElement();
                            String n = ze.getName();
                            if (!ze.isDirectory() && n.toLowerCase(Locale.ROOT).endsWith("/module.json")) {
                                String p = n.substring(0, n.length() - "module.json".length());
                                if (best == null || p.length() < best.length()) {
                                    best = p;
                                }
                            }
                        }
                        if (best != null) {
                            entry = zf.getEntry(best + "module.json");
                            archivePrefix = best;
                        }
                    }
                    if (entry == null) {
                        // без module.json тоже попробуем: класс модуля ищется автоматически
                        metaText = "{}";
                        archivePrefix = "";
                    } else {
                        try (InputStream in = zf.getInputStream(entry)) {
                            metaText = stripBOM(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                        }
                    }
                    var en = zf.entries();
                    while (en.hasMoreElements()) {
                        ZipEntry ze = en.nextElement();
                        String n = ze.getName();
                        if (ze.isDirectory() || !n.startsWith(archivePrefix)) continue;
                        String rel = n.substring(archivePrefix.length());
                        String low = rel.toLowerCase(Locale.ROOT);
                        if (low.endsWith(".class")) {
                            hasClasses = true;
                            classNames.add(rel.substring(0, rel.length() - 6).replace('/', '.'));
                        } else if (low.endsWith(".java")) {
                            sourceNames.add(rel);
                        }
                    }
                }
            }
        } catch (Exception e) {
            addReport(fileName, "-", fileName, "?", "?", false, "Не удалось открыть модуль: " + e.getMessage());
            return;
        }

        JsonObject meta;
        try {
            meta = JsonParser.parseString(metaText).getAsJsonObject();
        } catch (Exception e) {
            addReport(fileName, "-", fileName, "?", "?", false, "module.json не разобран: " + e.getMessage());
            return;
        }

        String entryClass = str(meta, "entry", "").trim().replace('/', '.').replace('\\', '.');
        if (entryClass.endsWith(".class")) entryClass = entryClass.substring(0, entryClass.length() - 6);
        String name = str(meta, "name", fileName.replaceAll("(?i)\\.(jar|zip)$", ""));
        String version = str(meta, "version", "1.0.0");
        String author = str(meta, "author", "unknown");
        String id = str(meta, "id", "");

        Path buildDir = null;
        try {
            List<URL> urls = new ArrayList<>();
            // Если в модуле уже есть готовые .class (например, собранный jar), грузим их,
            // а .java-исходники (src/...) игнорируем — в релизной игре их не скомпилировать.
            if (!sourceNames.isEmpty() && !hasClasses) {
                Path base = ConfigManager.modulesDir().resolve(".build");
                String safe = fileName.replaceAll("[^A-Za-z0-9_.\\-]", "_");
                Path srcDir = base.resolve(safe + ".src");
                buildDir = base.resolve(safe);
                // чистим предыдущую сборку
                deleteTree(srcDir);
                deleteTree(buildDir);
                Files.createDirectories(srcDir);
                Files.createDirectories(buildDir);

                // исходники всегда копируем в srcDir и срезаем UTF-8 BOM:
                // javac падает на «illegal character: '\ufeff'», если файл сохранён с BOM
                List<File> sourceFiles = new ArrayList<>();
                ZipFile zf = null;
                try {
                    if (!isDir) zf = new ZipFile(path.toFile());
                    for (String rel : sourceNames) {
                        byte[] data;
                        if (isDir) {
                            data = Files.readAllBytes(path.resolve(rel));
                        } else {
                            ZipEntry ze = zf.getEntry(archivePrefix + rel);
                            if (ze == null) continue;
                            try (InputStream in = zf.getInputStream(ze)) {
                                data = in.readAllBytes();
                            }
                        }
                        Path out = srcDir.resolve(rel).normalize();
                        if (!out.startsWith(srcDir)) continue;
                        Files.createDirectories(out.getParent());
                        Files.write(out, stripBOMBytes(data));
                        sourceFiles.add(out.toFile());
                    }
                } finally {
                    if (zf != null) zf.close();
                }

                String err = compileSources(sourceFiles, buildDir, path);
                if (err != null) {
                    addReport(fileName, id, name, version, author, false, err);
                    return;
                }
                urls.add(buildDir.toUri().toURL());
            }
            if (!isDir) {
                // ресурсы архива (и готовые .class, если исходников не было)
                urls.add(new URL("jar:" + path.toUri().toURL() + "!/"));
            } else {
                urls.add(path.toUri().toURL());
            }

            URLClassLoader loader = new URLClassLoader(urls.toArray(new URL[0]), Module.class.getClassLoader());
            LOADERS.add(loader);

            // Классы-модули: по entry из module.json либо автоопределением по классам модуля.
            List<Class<?>> targets = new ArrayList<>();
            if (!entryClass.isEmpty()) {
                Class<?> cls = null;
                try {
                    cls = Class.forName(entryClass, true, loader);
                } catch (Throwable ignored) {
                    // entry указан неверно — попробуем найти класс автоматически
                }
                if (cls != null) {
                    if (!Module.class.isAssignableFrom(cls)) {
                        addReport(fileName, id, name, version, author, false,
                                "Класс " + entryClass + " не наследует com.realvisuals.api.Module");
                        return;
                    }
                    targets.add(cls);
                }
            }
            if (targets.isEmpty()) {
                for (String cn : classNames) {
                    if (cn.contains("$")) continue; // вложенные/анонимные классы пропускаем
                    try {
                        Class<?> c = Class.forName(cn, false, loader);
                        if (Module.class.isAssignableFrom(c) && c != Module.class
                                && !c.isInterface() && !Modifier.isAbstract(c.getModifiers())) {
                            targets.add(c);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (targets.isEmpty()) {
                addReport(fileName, id, name, version, author, false,
                        entryClass.isEmpty() ? "Не найден класс модуля (наследник com.realvisuals.api.Module)"
                                : "Класс " + entryClass + " не найден в модуле");
                return;
            }

            boolean anyOk = false;
            String lastErr = "";
            for (Class<?> c : targets) {
                try {
                    var ctor = c.getDeclaredConstructor();
                    ctor.setAccessible(true);
                    Module module = (Module) ctor.newInstance();
                    ModuleManager.register(module, ModuleMeta.external(author, version, fileName));
                    addReport(fileName, module.id(), module.name(), version, author, true, "OK");
                    anyOk = true;
                } catch (Throwable t) {
                    Throwable cause = t;
                    while (cause.getCause() != null && cause.getCause() != cause) {
                        cause = cause.getCause();
                    }
                    lastErr = t.getClass().getSimpleName() + ": " + cause.getMessage();
                }
            }
            if (!anyOk) {
                addReport(fileName, id, name, version, author, false, lastErr);
            }
        } catch (Throwable t) {
            Throwable cause = t;
            while (cause.getCause() != null && cause.getCause() != cause) {
                cause = cause.getCause();
            }
            addReport(fileName, id, name, version, author, false, t.getClass().getSimpleName() + ": " + cause.getMessage());
        }
    }

    /** Компилирует .java исходники модуля через JDK-компилятор. Возвращает null при успехе или текст ошибки. */
    private static String compileSources(List<File> sources, Path buildDir, Path modulePath) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            return "Нет компилятора Java (javac): запустите игру через JDK 21 (например, Temurin JDK), а не JRE";
        }
        StringBuilder cp = new StringBuilder();
        String sysCp = System.getProperty("java.class.path", "");
        if (!sysCp.isEmpty()) {
            cp.append(sysCp);
        }
        try {
            URL loc = Module.class.getProtectionDomain().getCodeSource().getLocation();
            if (loc != null && "file".equals(loc.getProtocol())) {
                if (cp.length() > 0) cp.append(File.pathSeparatorChar);
                cp.append(new File(loc.toURI()).getPath());
            }
        } catch (Exception ignored) {
        }
        if (cp.length() > 0) cp.append(File.pathSeparatorChar);
        cp.append(buildDir);

        DiagnosticCollector<JavaFileObject> diags = new DiagnosticCollector<>();
        try (StandardJavaFileManager fm = compiler.getStandardFileManager(diags, null, StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> units = fm.getJavaFileObjectsFromFiles(sources);
            List<String> options = new ArrayList<>();
            options.add("-d");
            options.add(buildDir.toString());
            options.add("-classpath");
            options.add(cp.toString());
            options.add("-proc:none");
            options.add("-encoding");
            options.add("UTF-8");
            boolean ok = compiler.getTask(null, fm, diags, options, null, units).call();
            if (ok) {
                return null;
            }
            for (Diagnostic<? extends JavaFileObject> d : diags.getDiagnostics()) {
                if (d.getKind() == Diagnostic.Kind.ERROR) {
                    String src = d.getSource() != null ? d.getSource().getName() : "";
                    return "Ошибка компиляции " + src + ":" + d.getLineNumber() + ": " + d.getMessage(Locale.ROOT);
                }
            }
            return "Ошибка компиляции Java-исходников модуля";
        } catch (Exception e) {
            return "Ошибка компиляции: " + e.getMessage();
        }
    }

    private static void deleteTree(Path p) {
        try {
            if (!Files.exists(p)) return;
            try (Stream<Path> walk = Files.walk(p)) {
                walk.sorted(Comparator.reverseOrder()).forEach(x -> {
                    try {
                        Files.deleteIfExists(x);
                    } catch (Exception ignored) {
                    }
                });
            }
        } catch (Exception ignored) {
        }
    }

    private static String stripBOM(String s) {
        return s != null && !s.isEmpty() && s.charAt(0) == '\uFEFF' ? s.substring(1) : s;
    }

    private static byte[] stripBOMBytes(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF) {
            byte[] r = new byte[b.length - 3];
            System.arraycopy(b, 3, r, 0, r.length);
            return r;
        }
        return b;
    }

    private static String str(JsonObject o, String key, String def) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : def;
    }

    private static void addReport(String file, String id, String name, String version, String author, boolean ok, String message) {
        REPORT.add(new LoadedModule(file, id, name, version, author, ok, message));
        if (ok) {
            RealLyVisualsClient.LOGGER.info("[Мухосранск клиент] Модуль загружен: {} v{} ({})", name, version, file);
        } else {
            RealLyVisualsClient.LOGGER.warn("[Мухосранск клиент] Модуль не загружен ({}): {}", file, message);
        }
    }
}
