package com.vaultpass.app;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 100% offline RFC-4180 CSV password importer supporting Google Chrome, Edge, Brave,
 * Firefox, Bitwarden, and generic CSV exports. Zero network calls, 5 MB cap.
 */
public final class CsvImporter {
    public static final int MAX_CSV_BYTES = 5 * 1024 * 1024;

    public static final class ParseResult {
        public final List<VaultEntry> entries;
        public final int skippedRows;
        public ParseResult(List<VaultEntry> entries, int skippedRows) {
            this.entries = entries;
            this.skippedRows = skippedRows;
        }
    }

    private CsvImporter() {}

    public static ParseResult parse(String rawCsv) {
        List<VaultEntry> out = new ArrayList<>();
        if (rawCsv == null || rawCsv.trim().isEmpty()) {
            return new ParseResult(out, 0);
        }
        String text = rawCsv;
        if (text.charAt(0) == '\uFEFF') text = text.substring(1);

        List<List<String>> rows = parseRfc4180(text);
        if (rows.isEmpty()) return new ParseResult(out, 0);

        List<String> header = rows.get(0);
        Map<String, Integer> col = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            String key = header.get(i).trim().toLowerCase(Locale.ROOT)
                    .replace(" ", "_").replace("-", "_");
            if (!key.isEmpty() && !col.containsKey(key)) {
                col.put(key, i);
            }
        }

        int idxTitle = findCol(col, "name", "title", "service", "site", "website_name", "account");
        int idxUrl = findCol(col, "url", "login_uri", "uri", "website", "domain", "hostname", "origin");
        int idxUser = findCol(col, "username", "login_username", "user", "email", "login");
        int idxPass = findCol(col, "password", "login_password", "pass", "pw", "pwd");

        // Must at least have a password column
        if (idxPass < 0) {
            return new ParseResult(out, Math.max(0, rows.size() - 1));
        }

        int skipped = 0;
        long now = System.currentTimeMillis();
        for (int r = 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            if (isAllBlank(row)) continue;
            String pw = getCell(row, idxPass);
            if (pw.isEmpty()) {
                skipped++;
                continue;
            }
            String rawTitle = getCell(row, idxTitle).trim();
            String rawUrl = getCell(row, idxUrl).trim();
            String rawUser = getCell(row, idxUser).trim();

            String host = VaultEntry.normalizeHost(rawUrl);
            String title = rawTitle;
            if (title.isEmpty()) {
                title = !host.isEmpty() ? host : (!rawUser.isEmpty() ? rawUser : "Imported Login");
            }
            if (title.length() > 80) title = title.substring(0, 80);

            VaultEntry e = new VaultEntry();
            e.itemType = VaultEntry.TYPE_LOGIN;
            e.title = title;
            e.url = rawUrl.length() > 200 ? host : rawUrl;
            e.username = rawUser;
            e.password = pw;
            e.updatedAt = now;
            out.add(e);
        }
        return new ParseResult(out, skipped);
    }

    private static int findCol(Map<String, Integer> map, String... names) {
        for (String n : names) {
            Integer idx = map.get(n);
            if (idx != null) return idx;
        }
        return -1;
    }

    private static String getCell(List<String> row, int idx) {
        if (idx < 0 || idx >= row.size()) return "";
        String v = row.get(idx);
        return v == null ? "" : v;
    }

    private static boolean isAllBlank(List<String> row) {
        for (String s : row) {
            if (s != null && !s.trim().isEmpty()) return false;
        }
        return true;
    }

    private static List<List<String>> parseRfc4180(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        int len = text.length();
        for (int i = 0; i < len; i++) {
            char ch = text.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    cell.append(ch);
                }
            } else {
                if (ch == '"') {
                    inQuotes = true;
                } else if (ch == ',') {
                    row.add(cell.toString());
                    cell.setLength(0);
                } else if (ch == '\r') {
                    if (i + 1 < len && text.charAt(i + 1) == '\n') i++;
                    row.add(cell.toString());
                    cell.setLength(0);
                    rows.add(row);
                    row = new ArrayList<>();
                } else if (ch == '\n') {
                    row.add(cell.toString());
                    cell.setLength(0);
                    rows.add(row);
                    row = new ArrayList<>();
                } else {
                    cell.append(ch);
                }
            }
            if (rows.size() > 10000) break; // safety cap
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString());
            rows.add(row);
        }
        return rows;
    }
}
