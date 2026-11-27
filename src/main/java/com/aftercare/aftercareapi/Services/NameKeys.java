package com.aftercare.aftercareapi.Services;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Search keys for names: upper-case, accent-free, no separators. Pure; never logs. */
public final class NameKeys {

    private NameKeys() {
    }

    /** {@code "Gagnon-Tremblay"} gives [GAGNON, TREMBLAY]; {@code "St-Pierre"} gives [SAINT, PIERRE]; {@code "O'Brien"} gives [O, BRIEN]. */
    public static List<String> parts(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return out;
        }
        for (String piece : fold(raw).split("[\\s\\-'’]+")) {
            addPart(out, piece);
        }
        return out;
    }

    /** The parts joined without separator ({@code "Jean-François"} gives JEANFRANCOIS), or null when empty. */
    public static String of(String raw) {
        List<String> parts = parts(raw);
        return parts.isEmpty() ? null : String.join("", parts);
    }

    /** {@code " GAGNON TREMBLAY MARIE "} (last-name parts, then first-name parts, space-delimited), or null when both are empty. */
    public static String tokensColumn(String first, String last) {
        List<String> all = new ArrayList<>(parts(last));
        all.addAll(parts(first));
        return all.isEmpty() ? null : " " + String.join(" ", all) + " ";
    }

    /** Split on whitespace, comma, hyphen and apostrophe; each token through the part rule. */
    public static List<String> queryTokens(String query) {
        List<String> out = new ArrayList<>();
        if (query == null || query.isBlank()) {
            return out;
        }
        for (String piece : fold(query).split("[\\s,\\-'’]+")) {
            addPart(out, piece);
        }
        return out;
    }

    /** True when {@code token} is a prefix of the first key, of the last key, or of any part of the tokens column. */
    public static boolean matches(String token, String firstKey, String lastKey, String tokensColumn) {
        if (token == null || token.isEmpty()) {
            return false;
        }
        if ((firstKey != null && firstKey.startsWith(token)) || (lastKey != null && lastKey.startsWith(token))) {
            return true;
        }
        if (tokensColumn != null) {
            for (String part : tokensColumn.trim().split(" ")) {
                if (!part.isEmpty() && part.startsWith(token)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String fold(String raw) {
        String s = raw.replace("Œ", "OE").replace("œ", "OE").replace("Æ", "AE").replace("æ", "AE");
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return s.toUpperCase(Locale.ROOT);
    }

    private static void addPart(List<String> out, String piece) {
        String part = piece.replaceAll("[^A-Z0-9]", "");
        if (part.isEmpty()) {
            return;
        }
        if (part.equals("ST")) {
            part = "SAINT";
        } else if (part.equals("STE")) {
            part = "SAINTE";
        }
        out.add(part);
    }
}
