package com.my.televip.backup;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Pure-Java chat archive exporter that writes a single self-contained ZIP file containing:
 * <ul>
 *   <li>{@code index.html}: responsive overview listing all accounts and chats</li>
 *   <li>{@code chats/<account>_<dialogId>.html}: readable HTML transcript per chat</li>
 *   <li>{@code json/<account>_<dialogId>.json}: structured JSON of the exact same messages</li>
 * </ul>
 */
public final class ChatExporter {

    public static final class ChatMsg {
        public final int id;
        public final long dateSeconds;
        public final String sender;
        public final String text;
        public final String mediaPlaceholder;
        public final boolean deleted;
        public final boolean edited;

        public ChatMsg(int id, long dateSeconds, String sender, String text,
                       String mediaPlaceholder, boolean deleted, boolean edited) {
            this.id = id;
            this.dateSeconds = dateSeconds;
            this.sender = sender == null ? "" : sender;
            this.text = text == null ? "" : text;
            this.mediaPlaceholder = mediaPlaceholder;
            this.deleted = deleted;
            this.edited = edited;
        }
    }

    public static final class ChatBundle {
        public final long account;
        public final long dialogId;
        public final String title;
        public final List<ChatMsg> messages;

        public ChatBundle(long account, long dialogId, String title, List<ChatMsg> messages) {
            this.account = account;
            this.dialogId = dialogId;
            this.title = title == null ? String.valueOf(dialogId) : title;
            this.messages = messages;
        }
    }

    private ChatExporter() {
    }

    /**
     * Reads cached local chats from Telegram's SQLite databases across accounts 0..3 and writes
     * a self-contained ZIP archive to {@code destUri}.
     */
    public static void exportAllAccountsToUri(android.content.Context context, android.net.Uri destUri, Runnable onDone) {
        new Thread(() -> {
            java.util.List<ChatBundle> bundles = new java.util.ArrayList<>();
            try {
                for (int acc = 0; acc < 4; acc++) {
                    com.my.televip.virtuals.messenger.MessagesController mcCtrl =
                            com.my.televip.virtuals.messenger.MessagesController.getInstance(acc);
                    if (mcCtrl == null || mcCtrl.getMessagesController() == null) continue;
                    try {
                        long uid = new com.my.televip.virtuals.messenger.BaseController(mcCtrl.getMessagesController())
                                .getUserConfig().getClientUserId();
                        if (uid == 0L) continue;
                    } catch (Throwable ignored) {
                        continue;
                    }
                    com.my.televip.virtuals.messenger.MessagesStorage ms =
                            com.my.televip.virtuals.messenger.MessagesStorage.getInstance(acc);
                    if (ms == null) continue;
                    final int accountId = acc;
                    final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
                    ms.getStorageQueue().postRunnable(() -> {
                        com.my.televip.virtuals.SQLite.SQLiteCursor dc = null;
                        try {
                            com.my.televip.virtuals.SQLite.SQLiteDatabase db = ms.getDatabase();
                            if (db == null) return;
                            dc = db.queryFinalized("SELECT did FROM dialogs LIMIT 200", new Object[]{});
                            java.util.List<Long> dids = new java.util.ArrayList<>();
                            while (dc.next()) dids.add(dc.longValue(0));
                            dc.dispose();
                            dc = null;
                            for (long did : dids) {
                                java.util.List<ChatMsg> msgs = new java.util.ArrayList<>();
                                com.my.televip.virtuals.SQLite.SQLiteCursor mc = null;
                                try {
                                    mc = db.queryFinalized(
                                            "SELECT mid, date, data FROM messages_v2 WHERE uid = " + did
                                                    + " ORDER BY date DESC LIMIT 500", new Object[]{});
                                    while (mc.next()) {
                                        int mid = mc.intValue(0);
                                        long date = mc.longValue(1);
                                        com.my.televip.virtuals.tgnet.NativeByteBuffer buf = mc.byteBufferValue(2);
                                        String text = "";
                                        String mediaLabel = null;
                                        boolean deleted = false;
                                        if (buf.nativeByteBuffer != null) {
                                            try {
                                                com.my.televip.virtuals.tgnet.TLRPC.Message m =
                                                        com.my.televip.virtuals.tgnet.TLRPC.Message.TLdeserialize(
                                                                buf, buf.readInt32(false), false);
                                                if (m != null) {
                                                    text = m.getMessage() == null ? "" : m.getMessage();
                                                    mediaLabel = describeMedia(m.message);
                                                    deleted = (m.getFlags() & com.my.televip.features.ShowDeletedMessages.FLAG_DELETED) != 0;
                                                }
                                            } catch (Throwable ignored) {
                                            } finally {
                                                buf.reuse();
                                            }
                                        }
                                        msgs.add(new ChatMsg(mid, date, String.valueOf(did), text, mediaLabel, deleted, false));
                                    }
                                } catch (Throwable ignored) {
                                } finally {
                                    if (mc != null) mc.dispose();
                                }
                                if (!msgs.isEmpty()) {
                                    bundles.add(new ChatBundle(accountId, did, "Chat " + did, msgs));
                                }
                            }
                        } catch (Throwable ignored) {
                        } finally {
                            if (dc != null) dc.dispose();
                            latch.countDown();
                        }
                    });
                    latch.await(15, java.util.concurrent.TimeUnit.SECONDS);
                }
                try (java.io.OutputStream out = context.getContentResolver().openOutputStream(destUri)) {
                    if (out != null) writeZip(bundles, out);
                }
            } catch (Throwable t) {
                com.my.televip.logging.Logger.e(t);
            } finally {
                if (onDone != null) {
                    com.my.televip.application.AndroidUtilities.runOnUIThread(onDone);
                }
            }
        }, "OpenTeleVIP-ChatExport").start();
    }

    public static void writeZip(List<ChatBundle> chats, OutputStream rawOut) throws Exception {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));

        try (ZipOutputStream zip = new ZipOutputStream(rawOut)) {
            StringBuilder index = new StringBuilder();
            index.append("<!doctype html><html lang='en'><head><meta charset='utf-8'>")
                    .append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
                    .append("<title>OpenTeleVIP Chat Export</title>")
                    .append("<style>body{font-family:system-ui,sans-serif;background:#0b1020;color:#eef2fb;margin:0;padding:24px}")
                    .append("a{color:#22d3ee;text-decoration:none}table{width:100%;border-collapse:collapse;margin-top:16px}")
                    .append("td,th{padding:10px;border-bottom:1px solid #1d2640;text-align:left}</style></head><body>")
                    .append("<h1>OpenTeleVIP Chat Export</h1>")
                    .append("<table><tr><th>Account</th><th>Chat</th><th>Messages</th><th>Files</th></tr>");

            for (ChatBundle chat : chats) {
                String baseName = chat.account + "_" + chat.dialogId;
                String htmlPath = "chats/" + baseName + ".html";
                String jsonPath = "json/" + baseName + ".json";

                index.append("<tr><td>").append(chat.account)
                        .append("</td><td>").append(escapeHtml(chat.title))
                        .append("</td><td>").append(chat.messages.size())
                        .append("</td><td><a href='").append(htmlPath).append("'>HTML</a> · ")
                        .append("<a href='").append(jsonPath).append("'>JSON</a></td></tr>");

                // Per-chat HTML
                StringBuilder html = new StringBuilder();
                html.append("<!doctype html><html lang='en'><head><meta charset='utf-8'>")
                        .append("<title>").append(escapeHtml(chat.title)).append("</title>")
                        .append("<style>body{font-family:system-ui,sans-serif;background:#0b1020;color:#eef2fb;padding:20px;max-width:860px;margin:auto}")
                        .append(".m{background:#141b30;border:1px solid #1d2640;border-radius:12px;padding:12px;margin:8px 0}")
                        .append(".meta{font-size:12px;color:#97a1b9;margin-bottom:4px}.del{color:#f87171;font-weight:700}")
                        .append(".media{color:#38bdf8;font-style:italic}</style></head><body>")
                        .append("<p><a href='../index.html'>&larr; All Chats</a></p>")
                        .append("<h2>").append(escapeHtml(chat.title)).append("</h2>");

                JSONObject jsonRoot = new JSONObject();
                jsonRoot.put("account", chat.account);
                jsonRoot.put("dialogId", chat.dialogId);
                jsonRoot.put("title", chat.title);
                JSONArray jsonMsgs = new JSONArray();

                for (ChatMsg m : chat.messages) {
                    String ts = fmt.format(new Date(m.dateSeconds * 1000L)) + " UTC";
                    html.append("<div class='m'><div class='meta'>#").append(m.id)
                            .append(" · ").append(escapeHtml(m.sender))
                            .append(" · ").append(ts);
                    if (m.edited) html.append(" · edited");
                    if (m.deleted) html.append(" · <span class='del'>deleted</span>");
                    html.append("</div>");
                    if (m.mediaPlaceholder != null && !m.mediaPlaceholder.isEmpty()) {
                        html.append("<div class='media'>").append(escapeHtml(m.mediaPlaceholder)).append("</div>");
                    }
                    if (!m.text.isEmpty()) {
                        html.append("<div>").append(escapeHtml(m.text).replace("\n", "<br>")).append("</div>");
                    }
                    html.append("</div>");

                    JSONObject jm = new JSONObject();
                    jm.put("id", m.id);
                    jm.put("date", m.dateSeconds);
                    jm.put("sender", m.sender);
                    jm.put("text", m.text);
                    if (m.mediaPlaceholder != null) jm.put("media", m.mediaPlaceholder);
                    jm.put("deleted", m.deleted);
                    jm.put("edited", m.edited);
                    jsonMsgs.put(jm);
                }
                html.append("</body></html>");
                jsonRoot.put("messages", jsonMsgs);

                putEntry(zip, htmlPath, html.toString());
                putEntry(zip, jsonPath, jsonRoot.toString(2));
            }

            index.append("</table></body></html>");
            putEntry(zip, "index.html", index.toString());
        }
    }

    private static void putEntry(ZipOutputStream zip, String name, String content) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String describeMedia(Object messageObj) {
        if (messageObj == null) return null;
        try {
            Object media = messageObj.getClass().getField("media").get(messageObj);
            if (media == null) return null;
            String n = media.getClass().getSimpleName();
            if (n.contains("Empty")) return null;
            if (n.contains("Photo")) return "[Photo]";
            if (n.contains("Video")) return "[Video]";
            if (n.contains("Document")) return "[Document]";
            if (n.contains("Geo")) return "[Location]";
            if (n.contains("Contact")) return "[Contact]";
            if (n.contains("Poll")) return "[Poll]";
            return "[Media]";
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
