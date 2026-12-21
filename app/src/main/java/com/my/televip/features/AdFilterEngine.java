package com.my.televip.features;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java multi-language ad &amp; spam filter engine (supports up to 5,000 rules).
 * Handles:
 * <ul>
 *   <li>Zero-width / bidi / invisible character stripping</li>
 *   <li>Cyrillic, Greek, fullwidth and mathematical homoglyph folding to ASCII Latin</li>
 *   <li>Exact delimiter-bounded {@code @username} and {@code t.me/username} matching
 *       (so {@code t.me/kuai} never hides {@code t.me/kuaishou})</li>
 *   <li>Album ({@code grouped_id}) tracking so all photos/videos of a blocked album vanish together</li>
 * </ul>
 */
public final class AdFilterEngine {

    public static final int MAX_RULES = 5000;

    private static final Map<Character, Character> HOMOGLYPHS = new HashMap<>();

    static {
        // Cyrillic -> Latin lookalikes
        putHomoglyph('\u0430', 'a'); putHomoglyph('\u0435', 'e'); putHomoglyph('\u043E', 'o');
        putHomoglyph('\u0440', 'p'); putHomoglyph('\u0441', 'c'); putHomoglyph('\u0443', 'y');
        putHomoglyph('\u0445', 'x'); putHomoglyph('\u0455', 's'); putHomoglyph('\u0456', 'i');
        putHomoglyph('\u0458', 'j'); putHomoglyph('\u04BB', 'h'); putHomoglyph('\u043A', 'k');
        putHomoglyph('\u0410', 'a'); putHomoglyph('\u0412', 'b'); putHomoglyph('\u0415', 'e');
        putHomoglyph('\u041A', 'k'); putHomoglyph('\u041C', 'm'); putHomoglyph('\u041D', 'h');
        putHomoglyph('\u041E', 'o'); putHomoglyph('\u0420', 'p'); putHomoglyph('\u0421', 'c');
        putHomoglyph('\u0422', 't'); putHomoglyph('\u0425', 'x');
        // Greek -> Latin lookalikes
        putHomoglyph('\u03B1', 'a'); putHomoglyph('\u03B5', 'e'); putHomoglyph('\u03BF', 'o');
        putHomoglyph('\u03C1', 'p'); putHomoglyph('\u0391', 'a'); putHomoglyph('\u0392', 'b');
        putHomoglyph('\u0395', 'e'); putHomoglyph('\u039A', 'k'); putHomoglyph('\u039C', 'm');
        putHomoglyph('\u039D', 'n'); putHomoglyph('\u039F', 'o'); putHomoglyph('\u03A1', 'p');
        putHomoglyph('\u03A4', 't'); putHomoglyph('\u03A7', 'x');
    }

    private static void putHomoglyph(char from, char to) {
        HOMOGLYPHS.put(from, to);
    }

    private volatile Set<String> exactHandles = Collections.emptySet();
    private volatile List<String> keywords = Collections.emptyList();
    private final Set<Long> blockedGroupIds = Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    public void setRules(List<String> rawRules) {
        Set<String> handles = new HashSet<>();
        List<String> kw = new ArrayList<>();
        if (rawRules != null) {
            int count = 0;
            for (String line : rawRules) {
                if (count >= MAX_RULES) break;
                if (line == null) continue;
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                String norm = normalize(trimmed);
                if (norm.isEmpty()) continue;
                if (norm.startsWith("@")) {
                    String h = norm.substring(1);
                    if (!h.isEmpty()) {
                        handles.add(h);
                        count++;
                    }
                } else if (norm.startsWith("t.me/") || norm.startsWith("https://t.me/") || norm.startsWith("http://t.me/")) {
                    String h = extractTelegramHandle(norm);
                    if (!h.isEmpty()) {
                        handles.add(h);
                        count++;
                    } else {
                        kw.add(norm);
                        count++;
                    }
                } else {
                    kw.add(norm);
                    count++;
                }
            }
        }
        this.exactHandles = handles;
        this.keywords = kw;
    }

    public int ruleCount() {
        return exactHandles.size() + keywords.size();
    }

    public void clearBlockedGroups() {
        blockedGroupIds.clear();
    }

    public void markGroupBlocked(long groupedId) {
        if (groupedId != 0) blockedGroupIds.add(groupedId);
    }

    public boolean isGroupBlocked(long groupedId) {
        return groupedId != 0 && blockedGroupIds.contains(groupedId);
    }

    /** Strips invisible/zero-width/bidi chars, folds homoglyphs &amp; fullwidth ASCII, lowercases. */
    public static String normalize(String input) {
        if (input == null || input.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            // Strip zero-width, BOM, soft hyphen, bidi marks & formatting controls
            if (c == '\u200B' || c == '\u200C' || c == '\u200D' || c == '\u200E' || c == '\u200F'
                    || c == '\u2060' || c == '\uFEFF' || c == '\u00AD'
                    || (c >= '\u202A' && c <= '\u202E')
                    || (c >= '\u2066' && c <= '\u2069')) {
                continue;
            }
            // Fold fullwidth ASCII (FF01..FF5E)
            if (c >= '\uFF01' && c <= '\uFF5E') {
                c = (char) (c - 0xFEE0);
            }
            Character mapped = HOMOGLYPHS.get(c);
            if (mapped != null) c = mapped;
            sb.append(Character.toLowerCase(c));
        }
        return sb.toString();
    }

    /** True if {@code text} matches any configured keyword or exact @handle / t.me/handle rule. */
    public boolean matches(String text, List<String> extraUrls, List<String> usernames) {
        if (exactHandles.isEmpty() && keywords.isEmpty()) return false;

        if (usernames != null && !exactHandles.isEmpty()) {
            for (String u : usernames) {
                if (u == null) continue;
                String nu = normalize(u);
                if (nu.startsWith("@")) nu = nu.substring(1);
                if (exactHandles.contains(nu)) return true;
            }
        }

        if (text != null && !text.isEmpty()) {
            String normText = normalize(text);
            if (matchesNormalized(normText)) return true;
        }

        if (extraUrls != null) {
            for (String url : extraUrls) {
                if (url == null || url.isEmpty()) continue;
                String normUrl = normalize(url);
                if (matchesNormalized(normUrl)) return true;
            }
        }
        return false;
    }

    private boolean matchesNormalized(String norm) {
        for (String h : exactHandles) {
            if (containsBoundedHandle(norm, "@" + h) || containsBoundedHandle(norm, "t.me/" + h)) {
                return true;
            }
        }
        for (String k : keywords) {
            if (norm.contains(k)) return true;
        }
        return false;
    }

    /**
     * Checks that {@code needle} appears in {@code haystack} not immediately followed by a
     * username character ({@code [a-z0-9_]}), preventing {@code t.me/kuai} from matching
     * {@code t.me/kuaishou}.
     */
    public static boolean containsBoundedHandle(String haystack, String needle) {
        int idx = 0;
        while ((idx = haystack.indexOf(needle, idx)) >= 0) {
            int end = idx + needle.length();
            boolean startOk = idx == 0 || !isUsernameChar(haystack.charAt(idx - 1)) || needle.startsWith("@");
            boolean endOk = end == haystack.length() || !isUsernameChar(haystack.charAt(end));
            if (startOk && endOk) return true;
            idx = end;
        }
        return false;
    }

    private static boolean isUsernameChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_';
    }

    private static String extractTelegramHandle(String normUrl) {
        int idx = normUrl.indexOf("t.me/");
        if (idx < 0) return "";
        String rest = normUrl.substring(idx + 5);
        int end = 0;
        while (end < rest.length() && isUsernameChar(rest.charAt(end))) end++;
        return rest.substring(0, end).toLowerCase(Locale.US);
    }

    public static List<String> parseLines(String text) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        String[] lines = text.split("\\r?\\n");
        for (String line : lines) {
            String t = line.trim();
            if (!t.isEmpty() && !t.startsWith("#")) out.add(t);
        }
        return out;
    }
}
