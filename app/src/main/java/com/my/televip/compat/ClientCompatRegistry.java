package com.my.televip.compat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Registry of supported Telegram clients and their verified versions loaded from bundled
 * {@code compat.json}. Used by the Supported Clients card and update compatibility checks.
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

    private static volatile Map<String, ClientEntry> entries = Collections.emptyMap();
    private static volatile String checkedDate = "";
    private static volatile boolean loaded = false;

    private ClientCompatRegistry() {
    }

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        try (InputStream is = ClientCompatRegistry.class.getClassLoader().getResourceAsStream("compat.json")) {
            if (is == null) return;
            loadFromJson(readFully(is));
        } catch (Throwable ignored) {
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
            entries = Collections.unmodifiableMap(map);
            loaded = true;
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

    private static String readFully(InputStream is) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
