package com.evraz.therma.repository;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Нормализация идентификатора каупера к каноническому виду {@code VN-<n>} (AGENTS.md §3.1).
 * Входные данные исторически могли приходить в формате {@code STOVE_1} / {@code stove-1}.
 */
public final class CowperIds {

    private static final Pattern NON_CANONICAL = Pattern.compile("(?i)(?:stove|vn)[\\s_-]*(\\d+)");

    private CowperIds() {
    }

    public static String normalize(String rawId) {
        if (rawId == null) {
            return null;
        }
        String id = rawId.trim();
        if (id.isEmpty() || id.startsWith("VN-")) {
            return id;
        }
        Matcher matcher = NON_CANONICAL.matcher(id);
        if (matcher.matches()) {
            return "VN-" + matcher.group(1);
        }
        return id;
    }
}
