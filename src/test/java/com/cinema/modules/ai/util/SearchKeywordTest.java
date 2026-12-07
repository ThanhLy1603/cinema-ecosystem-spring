package com.cinema.modules.ai.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SearchKeywordTest {

    @Test
    void matchesWithoutAccentsAndIgnoresFillerWords() {
        assertTrue(SearchKeyword.matches("rạp Landmark", "Star Cineplex Landmark"));
        assertTrue(SearchKeyword.matches("lat mat", "Lật Mặt 7"));
        assertTrue(SearchKeyword.matches("Đà Lạt", "Rạp Đà Lạt"));
        assertFalse(SearchKeyword.matches("Đà Nẵng", "Star Cineplex Landmark", "Hồ Chí Minh"));
    }

    @Test
    void understandsCommonCityNicknames() {
        assertTrue(SearchKeyword.matches("Sài Gòn", "Star Cineplex Bitexco", "Hồ Chí Minh"));
        assertTrue(SearchKeyword.matches("TP.HCM", "Hồ Chí Minh"));
    }

    @Test
    void treatsBlankOrFillerOnlyKeywordsAsNoFilter() {
        assertTrue(SearchKeyword.isBlank("  "));
        assertTrue(SearchKeyword.isBlank("rạp"));
        assertTrue(SearchKeyword.matches(null, "Bất kỳ"));
    }
}
