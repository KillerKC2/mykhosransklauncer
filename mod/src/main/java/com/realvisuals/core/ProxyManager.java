package com.realvisuals.core;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.CookieStorage;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * «Обход IP» прямо в игре: трафик подключения Minecraft к серверу идёт через SOCKS5-прокси
 * (Netty-хендлер добавляется миксином ClientConnectionProxyMixin). При каждом включении
 * выбирается следующий рабочий прокси — внешний IP меняется.
 *
 * Бесплатный вариант: публичные SOCKS5-списки (несколько зеркал), кэшируются в
 * config/mukhosransk/free-proxies.txt; свои прокси и Tor (127.0.0.1:9050) можно добавить
 * в config/mukhosransk/proxies.txt (строки host:port или user:pass@host:port).
 * Бесплатные прокси нестабильны и медленные — перед выбором каждый проверяется через SOCKS5.
 */
public final class ProxyManager {
    public static final class Proxy {
        public final String host;
        public final int port;
        public final String user;
        public final String pass;

        public Proxy(String host, int port, String user, String pass) {
            this.host = host;
            this.port = port;
            this.user = user == null ? "" : user;
            this.pass = pass == null ? "" : pass;
        }

        @Override
        public String toString() {
            return (user.isEmpty() ? "" : user + "@") + host + ":" + port;
        }
    }

    private static final String[] FREE_SOURCES = {
            "https://cdn.jsdelivr.net/gh/TheSpeedX/PROXY-List@master/socks5.txt",
            "https://raw.githubusercontent.com/TheSpeedX/PROXY-List/master/socks5.txt",
            "https://cdn.jsdelivr.net/gh/proxifly/free-proxy-list@main/proxies/protocols/socks5/data.txt",
            "https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/protocols/socks5/data.txt",
            "https://www.proxy-list.download/api/v1/get?type=socks5",
            "https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=socks5&timeout=5000&format=text"
    };

    private static final CopyOnWriteArrayList<Proxy> PROXIES = new CopyOnWriteArrayList<>();
    private static volatile Proxy current = null;
    private static volatile String status = "Выключен";
    private static volatile boolean busy = false;
    private static volatile boolean pendingProxyAdd = false;
    private static volatile long generation = 0;
    private static volatile String lastListInfo = "";

    private ProxyManager() {
    }

    public static String status() {
        return status;
    }

    public static Proxy getCurrent() {
        return current;
    }

    // ------------------------------------------------------------ вызовы из миксина

    /** Вызывается из ClientConnection.connect перед созданием соединения (запоминает, что это удалённый сервер). */
    public static void noteConnectTarget(InetSocketAddress addr) {
        boolean loopback = false;
        if (addr != null) {
            if (addr.getAddress() != null) {
                loopback = addr.getAddress().isLoopbackAddress();
            } else {
                String h = addr.getHostString();
                loopback = "localhost".equalsIgnoreCase(h) || "127.0.0.1".equals(h) || "::1".equals(h);
            }
        }
        pendingProxyAdd = !loopback && AdminConfig.ipBypass && current != null;
    }

    /** Вызывается из ClientConnection.addHandlers: вернуть прокси, если это подключение нужно проксировать. */
    public static Proxy consumeProxyForConnect() {
        if (!pendingProxyAdd) return null;
        pendingProxyAdd = false;
        if (!AdminConfig.ipBypass) return null;
        return current;
    }

    // ------------------------------------------------------------ состояние

    public static void onClientInit() {
        loadLocalAndCache(PROXIES);
        if (AdminConfig.ipBypass) {
            rotate();
        }
    }

    public static void toggle() {
        if (AdminConfig.ipBypass) disable();
        else enable(true);
    }

    public static void enable(boolean announce) {
        AdminConfig.ipBypass = true;
        ConfigManager.save();
        if (announce) {
            ClientCommands.msg("Обход IP включён: ищу рабочий SOCKS5-прокси и выбираю новый IP...");
        }
        rotate();
    }

    public static void disable() {
        AdminConfig.ipBypass = false;
        current = null;
        pendingProxyAdd = false;
        generation++;
        status = "Выключен";
        ConfigManager.save();
        ClientCommands.msg("Обход IP выключен. Текущее подключение останется на старом IP до переподключения.");
    }

    // ------------------------------------------------------------ списки прокси

    private static Path localFile() {
        return ConfigManager.configDir().resolve("proxies.txt");
    }

    private static Path cacheFile() {
        return ConfigManager.configDir().resolve("free-proxies.txt");
    }

    private static Proxy parseLine(String line) {
        String s = line == null ? "" : line.trim();
        if (s.isEmpty() || s.startsWith("#") || s.startsWith("//")) return null;
        if (s.indexOf(' ') >= 0) s = s.split("\\s+")[0];
        if (s.indexOf('"') >= 0) s = s.replace("\"", "");
        if (s.indexOf('{') >= 0) {
            // JSON-подобная строка: попробуем вытащить "ip"/"host" и порт
            int hi = s.indexOf("\"ip\"");
            if (hi < 0) return null;
            return null;
        }
        if (s.contains("://")) s = s.substring(s.indexOf("://") + 3);
        if (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        String user = "";
        String pass = "";
        int at = s.lastIndexOf('@');
        if (at >= 0) {
            String cred = s.substring(0, at);
            s = s.substring(at + 1);
            int c = cred.indexOf(':');
            if (c >= 0) {
                user = cred.substring(0, c);
                pass = cred.substring(c + 1);
            } else {
                user = cred;
            }
        }
        String[] parts = s.split(":");
        if (parts.length < 2) return null;
        if (parts.length >= 4 && user.isEmpty()) {
            user = parts[2];
            pass = parts[3];
        }
        String host = parts[0].trim();
        int port;
        try {
            port = Integer.parseInt(parts[1].trim());
        } catch (Exception e) {
            return null;
        }
        if (host.isEmpty() || port <= 0 || port > 65535) return null;
        return new Proxy(host, port, user, pass);
    }

    private static List<Proxy> readProxyFile(Path f) {
        List<Proxy> out = new ArrayList<>();
        try {
            if (!Files.exists(f)) return out;
            for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                Proxy p = parseLine(line);
                if (p != null) out.add(p);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static void loadLocalAndCache(List<Proxy> out) {
        Set<String> seen = new HashSet<>();
        for (Proxy p : readProxyFile(localFile())) {
            if (seen.add(p.toString())) out.add(p);
        }
        for (Proxy p : readProxyFile(cacheFile())) {
            if (seen.add(p.toString())) out.add(p);
        }
    }

    private static String httpGetString(String url, int timeoutMs) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(timeoutMs);
        c.setReadTimeout(timeoutMs);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "MukhosranskClient/2.0");
        try (InputStream in = c.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } finally {
            c.disconnect();
        }
    }

    private static void refreshListBlocking() {
        List<Proxy> local = readProxyFile(localFile());
        Set<String> seen = new HashSet<>();
        for (Proxy p : local) seen.add(p.toString());
        List<Proxy> free = new ArrayList<>();
        int okSources = 0;
        for (String src : FREE_SOURCES) {
            if (free.size() > 3500) break;
            try {
                String body = httpGetString(src, 8000);
                if (body == null || body.isEmpty()) continue;
                int added = 0;
                for (String line : body.split("\\r?\\n")) {
                    Proxy p = parseLine(line);
                    if (p != null && seen.add(p.toString())) {
                        free.add(p);
                        added++;
                        if (free.size() > 4000) break;
                    }
                }
                if (added > 0) okSources++;
            } catch (Throwable ignored) {
            }
        }
        PROXIES.clear();
        PROXIES.addAll(local);
        PROXIES.addAll(free);
        try {
            Path cache = cacheFile();
            Files.createDirectories(cache.getParent());
            StringBuilder sb = new StringBuilder();
            for (Proxy p : PROXIES) sb.append(p.toString()).append('\n');
            Files.writeString(cache, sb.toString(), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
        lastListInfo = "свои: " + local.size() + ", бесплатные: " + free.size() + ", источников: " + okSources;
    }

    /** Скачать бесплатные SOCKS5-прокси из публичных списков (в фоне) и обновить список. */
    public static void downloadFree() {
        ClientCommands.msg("Загружаю бесплатные SOCKS5-прокси из публичных списков...");
        Thread t = new Thread(() -> {
            try {
                refreshListBlocking();
                status = "Список: " + PROXIES.size() + " прокси (" + lastListInfo + ")";
                ClientCommands.msg("Обход IP: " + status);
                if (AdminConfig.ipBypass) rotate();
            } catch (Throwable ex) {
                status = "Ошибка загрузки списков: " + ex;
                ClientCommands.msg("Обход IP: " + status);
            }
        }, "MukhosranskProxyList");
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------ проверка и ротация

    private static String serverHost() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.isInSingleplayer()) return null;
            ServerInfo si = mc.getCurrentServerEntry();
            if (si == null) return null;
            return ServerAddress.parse(si.address).getAddress();
        } catch (Throwable t) {
            return null;
        }
    }

    private static int serverPort() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.isInSingleplayer()) return 25565;
            ServerInfo si = mc.getCurrentServerEntry();
            if (si == null) return 25565;
            return ServerAddress.parse(si.address).getPort();
        } catch (Throwable t) {
            return 25565;
        }
    }

    private static byte[] readN(InputStream in, int n) throws Exception {
        byte[] buf = new byte[n];
        int off = 0;
        while (off < n) {
            int r = in.read(buf, off, n - off);
            if (r < 0) throw new Exception("EOF");
            off += r;
        }
        return buf;
    }

    private static boolean testProxy(Proxy p, String targetHost, int targetPort) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(p.host, p.port), 2200);
            s.setSoTimeout(2600);
            OutputStream out = s.getOutputStream();
            InputStream in = s.getInputStream();
            boolean hasAuth = p.user != null && !p.user.isEmpty();
            out.write(hasAuth ? new byte[]{5, 2, 0, 2} : new byte[]{5, 1, 0});
            out.flush();
            byte[] r = readN(in, 2);
            if (r[0] != 5) return false;
            if (r[1] == 2) {
                if (!hasAuth) return false;
                byte[] u = p.user.getBytes(StandardCharsets.UTF_8);
                byte[] pw = p.pass.getBytes(StandardCharsets.UTF_8);
                if (u.length > 255 || pw.length > 255) return false;
                byte[] auth = new byte[3 + u.length + pw.length];
                auth[0] = 1;
                auth[1] = (byte) u.length;
                System.arraycopy(u, 0, auth, 2, u.length);
                auth[2 + u.length] = (byte) pw.length;
                System.arraycopy(pw, 0, auth, 3 + u.length, pw.length);
                out.write(auth);
                out.flush();
                byte[] ar = readN(in, 2);
                if (ar[1] != 0) return false;
            } else if (r[1] != 0) {
                return false;
            }
            if (targetHost != null && !targetHost.isEmpty()) {
                byte[] hb = targetHost.getBytes(StandardCharsets.US_ASCII);
                if (hb.length > 255) return false;
                byte[] req = new byte[5 + hb.length + 2];
                req[0] = 5;
                req[1] = 1;
                req[2] = 0;
                req[3] = 3;
                req[4] = (byte) hb.length;
                System.arraycopy(hb, 0, req, 5, hb.length);
                req[5 + hb.length] = (byte) ((targetPort >> 8) & 0xff);
                req[5 + hb.length + 1] = (byte) (targetPort & 0xff);
                out.write(req);
                out.flush();
                byte[] rr = readN(in, 4);
                if (rr[0] != 5 || rr[1] != 0) return false;
                int atyp = rr[3] & 0xff;
                if (atyp == 1) readN(in, 4 + 2);
                else if (atyp == 4) readN(in, 16 + 2);
                else if (atyp == 3) {
                    byte[] lb = readN(in, 1);
                    readN(in, (lb[0] & 0xff) + 2);
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Найти следующий рабочий прокси (после последнего использованного) и выбрать его. */
    public static void rotate() {
        if (!AdminConfig.ipBypass) return;
        if (busy) {
            ClientCommands.msg("Обход IP: поиск прокси уже идёт...");
            return;
        }
        busy = true;
        final long gen = ++generation;
        final String targetHost = serverHost();
        final int targetPort = serverPort();
        Thread t = new Thread(() -> {
            try {
                if (PROXIES.isEmpty()) {
                    loadLocalAndCache(PROXIES);
                    if (PROXIES.isEmpty()) {
                        status = "Список пуст — загружаю бесплатные прокси...";
                        refreshListBlocking();
                    }
                }
                List<Proxy> list = new ArrayList<>(PROXIES);
                int n = list.size();
                if (n == 0) {
                    current = null;
                    status = "Список прокси пуст. Нажми «Загрузить бесплатные прокси» или добавь свой в config/mukhosransk/proxies.txt (Tor: 127.0.0.1:9050)";
                    ClientCommands.msg("Обход IP: " + status);
                    return;
                }
                int start = AdminConfig.proxyIndex + 1;
                if (start < 0) start = 0;
                start %= n;
                int attempts = Math.min(n, 40);
                long deadline = System.currentTimeMillis() + 70_000L;
                for (int k = 0; k < attempts; k++) {
                    if (gen != generation || !AdminConfig.ipBypass) return;
                    if (System.currentTimeMillis() > deadline) break;
                    int i = (start + k) % n;
                    Proxy p = list.get(i);
                    status = "Проверяю прокси " + (k + 1) + "/" + attempts + ": " + p;
                    if (testProxy(p, targetHost, targetPort)) {
                        if (gen != generation || !AdminConfig.ipBypass) return;
                        AdminConfig.proxyIndex = i;
                        current = p;
                        ConfigManager.save();
                        status = "Работает: " + p + " (прокси " + (i + 1) + " из " + n + "). При следующем включении будет другой.";
                        ClientCommands.msg("Обход IP: выбран прокси " + p + " — меняю IP (переподключение к серверу).");
                        reconnectIfNeeded();
                        return;
                    }
                }
                current = null;
                status = "Рабочий прокси не найден (проверено " + attempts + " из " + n + "). Нажми «Загрузить бесплатные прокси» или «Другой прокси».";
                ClientCommands.msg("Обход IP: " + status);
            } catch (Throwable ex) {
                status = "Ошибка поиска прокси: " + ex;
            } finally {
                busy = false;
            }
        }, "MukhosranskProxyPick");
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------ переподключение

    /** Переподключиться к текущему серверу, чтобы новый прокси (новый IP) применился. */
    public static void reconnectIfNeeded() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        if (mc.world == null || mc.isInSingleplayer()) {
            ClientCommands.msg("Обход IP: новый IP применится при следующем входе на сервер.");
            return;
        }
        ServerInfo si = mc.getCurrentServerEntry();
        if (si == null) {
            ClientCommands.msg("Обход IP: перезайди на сервер — новый IP применится при подключении.");
            return;
        }
        final ServerAddress addr;
        try {
            addr = ServerAddress.parse(si.address);
        } catch (Throwable t) {
            ClientCommands.msg("Обход IP: не удалось разобрать адрес сервера (" + si.address + ").");
            return;
        }
        final CookieStorage cookies = new CookieStorage(new HashMap<>(), new HashMap<>(), false);
        mc.execute(() -> {
            try {
                mc.disconnect(Text.literal("Обход IP: переподключение через прокси..."));
            } catch (Throwable ignored) {
            }
            Thread t = new Thread(() -> {
                try {
                    Thread.sleep(1200);
                } catch (InterruptedException ignored) {
                }
                mc.execute(() -> {
                    try {
                        ConnectScreen.connect(new TitleScreen(), mc, addr, si, false, cookies);
                    } catch (Throwable ex) {
                        ClientCommands.msg("Обход IP: переподключись вручную (" + ex + ").");
                    }
                });
            }, "MukhosranskReconnect");
            t.setDaemon(true);
            t.start();
        });
    }
}
