package com.cinema.modules.ai.util;

import com.cinema.common.util.SlugGenerator;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public final class SearchKeyword {

    private static final Set<String> FILLER_TOKENS = Set.of("rap", "cum", "phim", "cinema", "o", "tai");
    private static final Map<String, String> PHRASE_ALIASES = Map.of(
            "sai-gon", "ho-chi-minh",
            "tp-hcm", "ho-chi-minh",
            "tphcm", "ho-chi-minh",
            "hcm", "ho-chi-minh",
            "tp-ho-chi-minh", "ho-chi-minh",
            "hn", "ha-noi");

    private SearchKeyword() {
    }

    public static String toSearchText(String text) {
        return SlugGenerator.toSlug(text, "");
    }

    public static List<String> tokens(String keyword) {
        String keywordText = toSearchText(keyword);
        String aliasedKeywordText = PHRASE_ALIASES.getOrDefault(keywordText, keywordText);
        return Arrays.stream(aliasedKeywordText.split("-"))
                .filter(token -> !token.isEmpty() && !FILLER_TOKENS.contains(token))
                .toList();
    }

    public static boolean isBlank(String keyword) {
        return keyword == null || tokens(keyword).isEmpty();
    }

    public static boolean matches(String keyword, String... fields) {
        List<String> keywordTokens = tokens(keyword);
        if (keywordTokens.isEmpty()) {
            return true;
        }
        String fieldText = "-" + Arrays.stream(fields)
                .filter(Objects::nonNull)
                .map(SearchKeyword::toSearchText)
                .collect(Collectors.joining("-")) + "-";
        return keywordTokens.stream().allMatch(fieldText::contains);
    }
}
