package com.cinema.common.excel;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class SheetChanges {

    private static final String SUMMARY_PREFIX = "Thay đổi: ";

    private final List<String> labels = new ArrayList<>();

    public SheetChanges add(String label, boolean isChanged) {
        if (isChanged) {
            labels.add(label);
        }
        return this;
    }

    public SheetChanges addValue(String label, Object existingValue, Object requestedValue) {
        return add(label, !Objects.equals(existingValue, requestedValue));
    }

    public SheetChanges addText(String label, String existingText, String requestedText) {
        return add(label, !normalizeText(existingText).equals(normalizeText(requestedText)));
    }

    public SheetChanges addAmount(String label, BigDecimal existingAmount, BigDecimal requestedAmount) {
        boolean isSame = existingAmount == null || requestedAmount == null
                ? existingAmount == requestedAmount
                : existingAmount.compareTo(requestedAmount) == 0;
        return add(label, !isSame);
    }

    public boolean isEmpty() {
        return labels.isEmpty();
    }

    public String summary() {
        return SUMMARY_PREFIX + String.join(", ", labels);
    }

    private static String normalizeText(String text) {
        return text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFC).replace("\r\n", "\n").strip();
    }
}
