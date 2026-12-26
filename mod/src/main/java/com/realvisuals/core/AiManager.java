package com.realvisuals.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.Setting;
import net.minecraft.client.MinecraftClient;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.UUID;

/**
 * ИИ-помощник: собирает/меняет конфиг клиента по запросу.
 * Провайдеры: GigaChat (ключ авторизации → OAuth access_token → chat/completions)
 * и OpenAI-совместимый API (токен).
 */
public final class AiManager {
    private static final Gson GSON = new GsonBuilder().create();
    private static final String GIGA_OAUTH_URL = "https://ngw.devices.sberbank.ru:9441/api/v2/oauth";
    private static final String GIGA_CHAT_URL = "https://gigachat.devices.sberbank.ru/api/v1/chat/completions";

    private static volatile String status = "Готов";
    private static volatile String reply = "";
    private static volatile String applied = "";
    private static volatile JsonArray actions = new JsonArray();
    private static volatile boolean busy = false;

    private static volatile String gigaAccessToken = "";
    private static volatile long gigaAccessExpires = 0L;
    private static volatile String gigaTokenKey = "";

    private AiManager() {
    }

    public static String status() {
        return busy ? "Думает..." : status;
    }

    public static String reply() {
        return reply;
    }

    public static String applied() {
        return applied;
    }

    public static int actionCount() {
        return actions == null ? 0 : actions.size();
    }

    /** Очистить ключ активного провайдера (и кэш токена). */
    public static void clearKey() {
        AdminConfig.setAiActiveKey("");
        gigaAccessToken = "";
        gigaAccessExpires = 0L;
        gigaTokenKey = "";
    }

    /** Убрать «Bearer », кавычки и пробелы из ключа/токена. */
    public static String cleanKey(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.regionMatches(true, 0, "Bearer ", 0, 7)) s = s.substring(7).trim();
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length() - 1).trim();
        if (s.length() >= 2 && s.startsWith("'") && s.endsWith("'")) s = s.substring(1, s.length() - 1).trim();
        return s;
    }

    /** Короткое описание для статуса/команд. */
    public static String describe() {
        String key = AdminConfig.aiActiveKey();
        String keyState = key == null || key.isEmpty() ? "НЕ ЗАДАН"
                : "задан (…" + key.substring(Math.max(0, key.length() - 4)) + ")";
        StringBuilder sb = new StringBuilder();
        sb.append("Провайдер: ").append(AdminConfig.aiProviderName()).append(" · ключ: ").append(keyState);
        sb.append(" · модель: ").append(AdminConfig.aiModel);
        if (AdminConfig.isGiga()) {
            sb.append(" · scope: ").append(AdminConfig.aiGigaScope);
        } else {
            sb.append(" · URL: ").append(AdminConfig.aiBaseUrl);
        }
        sb.append(" · статус: ").append(status());
        if (!reply.isEmpty()) sb.append(" · ответ: ").append(trunc(reply, 160));
        if (actionCount() > 0) sb.append(" · действий: ").append(actionCount());
        return sb.toString();
    }

    public static void ask(String prompt) {
        if (busy) {
            status = "Уже думает — подожди ответа";
            return;
        }
        if (prompt == null || prompt.trim().isEmpty()) {
            status = "Введи запрос";
            return;
        }
        String key = AdminConfig.aiActiveKey().trim();
        if (key.isEmpty()) {
            status = AdminConfig.isGiga()
                    ? "Нет ключа GigaChat — задай: .ai gigachat <ключ>"
                    : "Нет токена — задай: .ai key <токен>";
            return;
        }
        busy = true;
        status = "Отправляю запрос...";
        final String userPrompt = prompt.trim();
        Thread t = new Thread(() -> {
            try {
                String content = AdminConfig.isGiga() ? askGiga(key, userPrompt) : askOpenAi(key, userPrompt);
                if (content == null) return;
                parseAnswer(content);
                int n = actionCount();
                notifyUser("ИИ: " + trunc(reply, 260));
                if (n > 0) notifyUser("ИИ: действий — " + n + ". Применить: .ai apply");
            } catch (Throwable ex) {
                status = "Ошибка: " + ex;
                notifyUser("ИИ: " + status);
            } finally {
                busy = false;
            }
        }, "MukhosranskAI");
        t.setDaemon(true);
        t.start();
    }

    /** Запрос к OpenAI-совместимому API. Возвращает content ответа или null (статус уже выставлен). */
    private static String askOpenAi(String token, String prompt) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("model", AdminConfig.aiModel);
        JsonArray msgs = new JsonArray();
        msgs.add(msg("system", systemPrompt()));
        msgs.add(msg("user", prompt));
        body.add("messages", msgs);
        body.addProperty("temperature", 0.2);
        HttpURLConnection c = open(AdminConfig.aiBaseUrl);
        c.setConnectTimeout(15000);
        c.setReadTimeout(45000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Authorization", "Bearer " + token);
        c.setRequestProperty("User-Agent", "MukhosranskClient/2.2.2");
        try (OutputStream os = c.getOutputStream()) {
            os.write(GSON.toJson(body).getBytes(StandardCharsets.UTF_8));
        }
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String text = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        c.disconnect();
        if (code < 200 || code >= 300) {
            status = "Ошибка HTTP " + code + ": " + trunc(text, 160);
            return null;
        }
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        return root.getAsJsonArray("choices").get(0).getAsJsonObject()
                .getAsJsonObject("message").get("content").getAsString();
    }

    /** Запрос к GigaChat: OAuth-токен по ключу авторизации, затем chat/completions. */
    private static String askGiga(String authKey, String prompt) throws Exception {
        for (int attempt = 0; attempt < 2; attempt++) {
            String access = gigaAccessToken(authKey);
            status = "Отправляю запрос...";
            JsonObject body = new JsonObject();
            body.addProperty("model", AdminConfig.aiModel);
            JsonArray msgs = new JsonArray();
            msgs.add(msg("system", systemPrompt()));
            msgs.add(msg("user", prompt));
            body.add("messages", msgs);
            body.addProperty("temperature", 0.2);
            HttpURLConnection c = open(GIGA_CHAT_URL);
            c.setConnectTimeout(15000);
            c.setReadTimeout(60000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("Authorization", "Bearer " + access);
            c.setRequestProperty("User-Agent", "MukhosranskClient/2.2.2");
            try (OutputStream os = c.getOutputStream()) {
                os.write(GSON.toJson(body).getBytes(StandardCharsets.UTF_8));
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String text = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
            c.disconnect();
            if (code == 401 && attempt == 0) {
                gigaAccessToken = "";
                gigaAccessExpires = 0L;
                gigaTokenKey = "";
                continue;
            }
            if (code < 200 || code >= 300) {
                status = "GigaChat HTTP " + code + ": " + trunc(text, 160);
                return null;
            }
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            return root.getAsJsonArray("choices").get(0).getAsJsonObject()
                    .getAsJsonObject("message").get("content").getAsString();
        }
        status = "GigaChat: не удалось получить токен";
        return null;
    }

    private static synchronized String gigaAccessToken(String authKey) throws Exception {
        long now = System.currentTimeMillis();
        if (!gigaAccessToken.isEmpty() && gigaTokenKey.equals(authKey) && now < gigaAccessExpires - 60000L) {
            return gigaAccessToken;
        }
        status = "Получаю токен GigaChat...";
        HttpURLConnection c = open(GIGA_OAUTH_URL);
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("Authorization", "Basic " + authKey);
        c.setRequestProperty("RqUID", UUID.randomUUID().toString());
        c.setRequestProperty("User-Agent", "MukhosranskClient/2.2.2");
        String scope = AdminConfig.aiGigaScope == null || AdminConfig.aiGigaScope.isEmpty()
                ? AdminConfig.AI_DEFAULT_SCOPE_GIGA : AdminConfig.aiGigaScope;
        byte[] payload = ("scope=" + scope).getBytes(StandardCharsets.UTF_8);
        try (OutputStream os = c.getOutputStream()) {
            os.write(payload);
        }
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String text = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        c.disconnect();
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("GigaChat OAuth HTTP " + code + ": " + trunc(text, 160));
        }
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        String token = root.has("access_token") ? root.get("access_token").getAsString() : "";
        if (token.isEmpty()) throw new IllegalStateException("GigaChat OAuth: нет access_token в ответе");
        long expires = now + 25L * 60L * 1000L;
        try {
            if (root.has("expires_at")) {
                long v = root.get("expires_at").getAsLong();
                if (v > now) expires = v;
            }
        } catch (Exception ignored) {
        }
        gigaAccessToken = token;
        gigaAccessExpires = expires;
        gigaTokenKey = authKey;
        return token;
    }

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        if (c instanceof HttpsURLConnection h) {
            try {
                // GigaChat использует сертификаты Минцифры, которых может не быть в cacerts JDK — доверяем TLS-соединению
                SSLContext sc = SSLContext.getInstance("TLS");
                sc.init(null, new TrustManager[]{new X509TrustManager() {
                    @Override
                    public void checkClientTrusted(X509Certificate[] chain, String authType) {
                    }

                    @Override
                    public void checkServerTrusted(X509Certificate[] chain, String authType) {
                    }

                    @Override
                    public X509Certificate[] getAcceptedIssuers() {
                        return new X509Certificate[0];
                    }
                }}, new SecureRandom());
                h.setSSLSocketFactory(sc.getSocketFactory());
                h.setHostnameVerifier((host, session) -> true);
            } catch (Exception ignored) {
            }
        }
        return c;
    }

    private static void notifyUser(String s) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null) {
                mc.execute(() -> ClientCommands.msg(s));
            } else {
                ConsoleLog.add("[Мухосранск] " + s);
            }
        } catch (Throwable ignored) {
        }
    }

    private static JsonObject msg(String role, String content) {
        JsonObject o = new JsonObject();
        o.addProperty("role", role);
        o.addProperty("content", content);
        return o;
    }

    private static void parseAnswer(String content) {
        try {
            String s = content == null ? "" : content.trim();
            int a = s.indexOf('{');
            int b = s.lastIndexOf('}');
            if (a >= 0 && b > a) s = s.substring(a, b + 1);
            JsonObject o = JsonParser.parseString(s).getAsJsonObject();
            reply = o.has("reply") ? o.get("reply").getAsString() : content;
            if (o.has("actions") && o.get("actions").isJsonArray()) {
                actions = o.getAsJsonArray("actions");
            } else {
                actions = new JsonArray();
            }
            status = "Ответ получен · действий: " + actions.size();
        } catch (Throwable ex) {
            reply = content == null ? "" : content;
            actions = new JsonArray();
            status = "Ответ получен (не JSON — действия не извлечены)";
        }
    }

    private static String systemPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("Ты — конструктор конфигов Minecraft-клиента Mukhosransk. Ответь СТРОГО одним JSON без markdown: ");
        sb.append("{\"reply\":\"краткий ответ\",\"actions\":[{\"op\":\"enable|disable\",\"module\":\"id\"},{\"op\":\"set\",\"module\":\"id\",\"setting\":\"id\",\"value\":...}]}. ");
        sb.append("Модули (id: имя [категория] on/off; настройки id=значение):\n");
        for (Module m : ModuleManager.all()) {
            sb.append("- ").append(m.id()).append(": ").append(m.name()).append(" [").append(m.category().name()).append("] ")
                    .append(m.isEnabled() ? "on" : "off");
            if (!m.settings().isEmpty()) {
                sb.append(" | ");
                for (Setting<?> s : m.settings()) {
                    sb.append(s.id()).append("=").append(String.valueOf(s.save())).append("; ");
                }
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    public static void applyActions() {
        JsonArray arr = actions;
        if (arr == null || arr.size() == 0) {
            applied = "Нет действий для применения";
            return;
        }
        int ok = 0;
        StringBuilder errs = new StringBuilder();
        for (JsonElement el : arr) {
            try {
                if (!el.isJsonObject()) continue;
                JsonObject o = el.getAsJsonObject();
                String op = o.has("op") ? o.get("op").getAsString() : "";
                String mid = o.has("module") ? o.get("module").getAsString() : "";
                Module m = ModuleManager.byId(mid);
                if (m == null) {
                    for (Module x : ModuleManager.all()) {
                        if (x.id().equalsIgnoreCase(mid) || x.name().equalsIgnoreCase(mid)) {
                            m = x;
                            break;
                        }
                    }
                }
                if (m == null) {
                    errs.append("нет модуля ").append(mid).append("; ");
                    continue;
                }
                if (op.equalsIgnoreCase("enable")) {
                    if (m.category() == com.realvisuals.api.Category.HACK && !AdminConfig.hackMode) {
                        errs.append("чит-модули только в скрытом режиме; ");
                        continue;
                    }
                    m.loadEnabled(true);
                    ok++;
                } else if (op.equalsIgnoreCase("disable")) {
                    m.loadEnabled(false);
                    ok++;
                } else if (op.equalsIgnoreCase("set")) {
                    String sid = o.has("setting") ? o.get("setting").getAsString() : "";
                    for (Setting<?> s : m.settings()) {
                        if (s.id().equalsIgnoreCase(sid)) {
                            s.load(GSON.fromJson(o.get("value"), Object.class));
                            ok++;
                            break;
                        }
                    }
                }
            } catch (Throwable t) {
                errs.append(t.getMessage()).append("; ");
            }
        }
        ConfigManager.save();
        applied = "Применено действий: " + ok + (errs.length() > 0 ? " (ошибки: " + trunc(errs.toString(), 80) + ")" : "");
        status = applied;
        notifyUser("ИИ: " + applied);
    }

    private static String trunc(String s, int n) {
        if (s == null) return "";
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }
}
