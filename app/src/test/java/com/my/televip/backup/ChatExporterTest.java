package com.my.televip.backup;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class ChatExporterTest {

    @Test
    public void exportsIndexHtmlPerChatHtmlAndJson() throws Exception {
        ChatExporter.ChatMsg msg = new ChatExporter.ChatMsg(
                42, 1700000000L, "Alice", "<script>alert(1)</script>", "[Photo]", true, true);
        ChatExporter.ChatBundle bundle = new ChatExporter.ChatBundle(
                100L, 200L, "Alice", Collections.singletonList(msg));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ChatExporter.writeZip(Collections.singletonList(bundle), out);

        Set<String> names = new HashSet<>();
        String htmlContent = "";
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                names.add(entry.getName());
                if (entry.getName().endsWith(".html") && entry.getName().startsWith("chats/")) {
                    ByteArrayOutputStream buf = new ByteArrayOutputStream();
                    byte[] tmp = new byte[1024];
                    int n;
                    while ((n = zip.read(tmp)) != -1) buf.write(tmp, 0, n);
                    htmlContent = buf.toString("UTF-8");
                }
            }
        }
        assertTrue(names.contains("index.html"));
        assertTrue(names.contains("chats/100_200.html"));
        assertTrue(names.contains("json/100_200.json"));
        assertTrue(htmlContent.contains("&lt;script&gt;"));
        assertTrue(htmlContent.contains("[Photo]"));
        assertTrue(htmlContent.contains("deleted"));
    }
}
