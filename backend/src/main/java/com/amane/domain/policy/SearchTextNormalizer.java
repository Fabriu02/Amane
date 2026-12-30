package com.amane.domain.policy;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure text normalization policy for flexible multi-title catalog search (F-TRK-001, ADR-005).
 * Strips diacritics, lowercases, collapses punctuation/symbols into single spaces and extracts up to 5 tokens.
 */
public final class SearchTextNormalizer {

    private static final int MAX_TOKENS = 5;
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private SearchTextNormalizer() {
    }

    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        String withoutDiacritics = DIACRITICS.matcher(decomposed).replaceAll("");
        String lowerCased = withoutDiacritics.toLowerCase(Locale.ROOT);
        String spaced = NON_ALPHANUMERIC.matcher(lowerCased).replaceAll(" ");
        return WHITESPACE.matcher(spaced).replaceAll(" ").trim();
    }

    public static List<String> tokens(String input) {
        String normalized = normalize(input);
        if (normalized.isEmpty()) {
            return List.of();
        }
        return Arrays.stream(normalized.split(" "))
                .filter(token -> !token.isEmpty())
                .limit(MAX_TOKENS)
                .toList();
    }
}
