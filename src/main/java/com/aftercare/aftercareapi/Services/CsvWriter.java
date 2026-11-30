package com.aftercare.aftercareapi.Services;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Minimal CSV for staff downloads (shared by PRIV-A-25 and PRIV-A-24): UTF-8 with a BOM so spreadsheets open accents
 * correctly, CRLF line ends, a cell is quoted when it holds the separator, a quote or a line break, and a cell that would be
 * read as a formula (first character = + - @ tab or CR) gets a leading apostrophe. Separator: ';' for fr-CA, ',' for en-CA.
 */
public final class CsvWriter {

    private CsvWriter() {
    }

    public static char separatorFor(boolean french) {
        return french ? ';' : ',';
    }

    public static byte[] write(List<String> header, List<? extends List<String>> rows, char separator) {
        StringBuilder sb = new StringBuilder("﻿");
        line(sb, header, separator);
        for (List<String> row : rows) {
            line(sb, row, separator);
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void line(StringBuilder sb, List<String> cells, char separator) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                sb.append(separator);
            }
            sb.append(cell(cells.get(i), separator));
        }
        sb.append("\r\n");
    }

    static String cell(String raw, char separator) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String v = raw;
        char first = v.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            v = "'" + v;
        }
        if (v.indexOf(separator) >= 0 || v.indexOf('"') >= 0 || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
