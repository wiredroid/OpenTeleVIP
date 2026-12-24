package com.my.televip.compat;

import com.my.televip.utils.ModuleResources;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Registry of supported Telegram clients and their verified versions loaded from bundled
 * {@code compat.json} (via {@link ModuleResources}, with an embedded fallback so the list is
 * never empty even under {@code InMemoryDexClassLoader}).
 */
public final class ClientCompatRegistry {

    public enum Status { TESTED_OK, BROKEN, UNKNOWN }

    public static final class ClientEntry {
        public final String packageName;
        public final String displayName;
        public final List<String> okVersions;
        public final List<String> brokenVersions;
        public final String url;

        public ClientEntry(String packageName, String displayName, List<String> okVersions, List<String> brokenVersions, String url) {
            this.packageName = packageName;
            this.displayName = displayName;
            this.okVersions = Collections.unmodifiableList(okVersions);
            this.brokenVersions = Collections.unmodifiableList(brokenVersions);
            this.url = url;
        }

        public String latestVersion() {
            return okVersions.isEmpty() ? "" : okVersions.get(0);
        }
    }

    /** Embedded mirror of {@code compat.json} so Supported Clients never renders empty. */
    private static final String FALLBACK_COMPAT_JSON =
            "{\n"
            + "  \"checked\": \"2026-12-24\",\n"
            + "  \"module\": \"2.2.10\",\n"
            + "  \"clients\": {\n"
            + "    \"org.telegram.messenger\": { \"name\": \"Telegram\", \"ok\": [\"13.4.6\", \"13.3.1\"], \"broken\": [], \"url\": \"https://telegram.org/android\" },\n"
            + "    \"org.telegram.messenger.beta\": { \"name\": \"Telegram Beta\", \"ok\": [\"13.4.7\"], \"broken\": [], \"url\": \"https://telegram.org/android\" },\n"
            + "    \"org.telegram.messenger.web\": { \"name\": \"Telegram (Direct)\", \"ok\": [\"13.4.6\"], \"broken\": [], \"url\": \"https://telegram.org/android\" },\n"
            + "    \"tw.nekomimi.nekogram\": { \"name\": \"Nekogram\", \"ok\": [\"13.4.6\"], \"broken\": [], \"url\": \"https://github.com/Nekogram/Nekogram/releases\" },\n"
            + "    \"uz.unnarsx.cherrygram\": { \"name\": \"Cherrygram\", \"ok\": [\"11.7.0\", \"13.4.6\"], \"broken\": [], \"url\": \"https://github.com/arsLan4k1390/Cherrygram/releases\" },\n"
            + "    \"ua.entaytion.entinygram\": { \"name\": \"EntinyGram\", \"ok\": [\"13.4.6\"], \"broken\": [], \"url\": \"https://github.com/entaytion/EntinyGram/releases\" },\n"
            + "    \"org.forkgram.messenger\": { \"name\": \"Forkgram\", \"ok\": [\"13.4.7.0\"], \"broken\": [], \"url\": \"https://github.com/forkgram/TelegramAndroid/releases\" },\n"
            + "    \"org.forkgram.classic\": { \"name\": \"Forkgram Classic\", \"ok\": [\"13.3.15.0\", \"13.3.10.0\"], \"broken\": [], \"url\": \"https://github.com/Forkgram/forkgram-classic/releases\" },\n"
            + "    \"ir.ilmili.telegraph\": { \"name\": \"Graph Messenger\", \"ok\": [\"13.4.6.2\", \"13.4.6.1\"], \"broken\": [], \"url\": \"https://play.google.com/store/apps/details?id=ir.ilmili.telegraph\" },\n"
            + "    \"com.iMe.android\": { \"name\": \"iMe\", \"ok\": [\"13.4.7\", \"13.4.6\"], \"broken\": [], \"url\": \"https://imem.app\" },\n"
            + "    \"it.belloworld.mercurygram\": { \"name\": \"Mercurygram\", \"ok\": [\"13.2.2.1\"], \"broken\": [], \"url\": \"https://github.com/Mercurygram/Mercurygram/releases\" },\n"
            + "    \"momo.gram\": { \"name\": \"Momogram\", \"ok\": [\"13.4.6\"], \"broken\": [], \"url\": \"https://github.com/dic1911/Momogram/releases\" },\n"
            + "    \"xyz.nextalone.nagram\": { \"name\": \"Nagram\", \"ok\": [\"13.4.6\", \"13.2.2\"], \"broken\": [], \"url\": \"https://github.com/NextAlone/Nagram/releases\" },\n"
            + "    \"nu.gpu.nagramx\": { \"name\": \"NagramX\", \"ok\": [\"12.9.2\"], \"broken\": [], \"url\": \"https://github.com/risin42/NagramX/releases\" },\n"
            + "    \"fork.risin42.nagramx\": { \"name\": \"NagramX Fork\", \"ok\": [\"13.4.6\"], \"broken\": [], \"url\": \"https://github.com/risin42/NagramX/releases\" },\n"
            + "    \"app.nicegram\": { \"name\": \"Nicegram\", \"ok\": [\"1.68.0\", \"1.67.1\"], \"broken\": [], \"url\": \"https://github.com/nicegram/Nicegram-Android/releases\" },\n"
            + "    \"org.telegram.plus\": { \"name\": \"Plus Messenger\", \"ok\": [\"13.4.6.1\", \"13.2.2.2\"], \"broken\": [], \"url\": \"https://play.google.com/store/apps/details?id=org.telegram.plus\" },\n"
            + "    \"ru.dahl.messenger\": { \"name\": \"Telega\", \"ok\": [\"2.5.2\"], \"broken\": [], \"url\": \"https://telega.one\" },\n"
            + "    \"org.telegram.group\": { \"name\": \"Turrit\", \"ok\": [\"1.9.0.5.1\"], \"broken\": [], \"url\": \"https://turrit.org\" }\n"
            + "  }\n"
            + "}";

    private static volatile Map<String, ClientEntry> entries = Collections.emptyMap();
    private static volatile String checkedDate = "";
    private static volatile boolean loaded = false;

    private ClientCompatRegistry() {
    }

    public static synchronized void ensureLoaded() {
        if (loaded && !entries.isEmpty()) return;
        try {
            String json = ModuleResources.readText("compat.json");
            if (json != null && !json.trim().isEmpty()) {
                loadFromJson(json);
            }
        } catch (Throwable ignored) {
        }
        if (entries.isEmpty()) {
            loadFromJson(FALLBACK_COMPAT_JSON);
        }
    }

    public static void loadFromJson(String json) {
        try {
            JSONObject root = new JSONObject(json);
            checkedDate = root.optString("checked", "");
            JSONObject clients = root.optJSONObject("clients");
            if (clients == null) return;
            Map<String, ClientEntry> map = new LinkedHashMap<>();
            JSONArray keys = clients.names();
            if (keys == null) return;
            for (int i = 0; i < keys.length(); i++) {
                String pkg = keys.getString(i);
                JSONObject o = clients.optJSONObject(pkg);
                if (o == null) continue;
                List<String> ok = toStringList(o.optJSONArray("ok"));
                List<String> broken = toStringList(o.optJSONArray("broken"));
                String name = o.optString("name", pkg);
                String url = o.optString("url", "https://telegram.org/android");
                map.put(pkg, new ClientEntry(pkg, name, ok, broken, url));
            }
            if (!map.isEmpty()) {
                entries = Collections.unmodifiableMap(map);
                loaded = true;
            }
        } catch (Throwable ignored) {
        }
    }

    public static String getCheckedDate() {
        ensureLoaded();
        return checkedDate;
    }

    public static List<ClientEntry> getAllClients() {
        ensureLoaded();
        return new ArrayList<>(entries.values());
    }

    public static ClientEntry getClient(String pkg) {
        ensureLoaded();
        return pkg == null ? null : entries.get(pkg);
    }

    public static Status checkVersion(String pkg, String version) {
        ensureLoaded();
        ClientEntry entry = getClient(pkg);
        if (entry == null || version == null || version.isEmpty()) return Status.UNKNOWN;
        String clean = version.trim();
        for (String b : entry.brokenVersions) {
            if (clean.equals(b) || clean.startsWith(b)) return Status.BROKEN;
        }
        for (String ok : entry.okVersions) {
            if (clean.equals(ok) || clean.startsWith(ok)) return Status.TESTED_OK;
        }
        return Status.UNKNOWN;
    }

    private static List<String> toStringList(JSONArray arr) {
        List<String> list = new ArrayList<>();
        if (arr == null) return list;
        for (int i = 0; i < arr.length(); i++) {
            String s = arr.optString(i, "");
            if (!s.isEmpty()) list.add(s);
        }
        return list;
    }
}
