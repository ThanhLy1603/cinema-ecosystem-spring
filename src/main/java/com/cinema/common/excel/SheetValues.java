package com.cinema.common.excel;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class SheetValues {

    private static final DateTimeFormatter DAY_FIRST_DATE =
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter CLOCK_TIME =
            DateTimeFormatter.ofPattern("H:mm").withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern AMOUNT_SEPARATORS = Pattern.compile("[\\s.,đ]");
    private static final Pattern DIGITS = Pattern.compile("\\d{1,12}");

    private SheetValues() {
    }

    public static LocalDate parseDate(String value, String label, List<String> errors) {
        if (value.isEmpty()) {
            errors.add("Thiếu " + label);
            return null;
        }
        try {
            return value.contains("-") ? LocalDate.parse(value) : LocalDate.parse(value, DAY_FIRST_DATE);
        } catch (DateTimeException dateTimeException) {
            errors.add(label + " phải có dạng ngày/tháng/năm, ví dụ 25/12/2026");
            return null;
        }
    }

    public static LocalTime parseTime(String value, String label, List<String> errors) {
        if (value.isEmpty()) {
            errors.add("Thiếu " + label);
            return null;
        }
        try {
            return LocalTime.parse(value, CLOCK_TIME);
        } catch (DateTimeException dateTimeException) {
            errors.add(label + " phải có dạng giờ:phút, ví dụ 19:30");
            return null;
        }
    }

    public static BigDecimal parseAmount(String value, String label, List<String> errors) {
        if (value.isEmpty()) {
            return null;
        }
        String digits = AMOUNT_SEPARATORS.matcher(value).replaceAll("");
        if (!DIGITS.matcher(digits).matches()) {
            errors.add(label + " chỉ gồm chữ số");
            return null;
        }
        return new BigDecimal(digits);
    }

    public static Integer parseCount(String value, String label, List<String> errors) {
        if (value.isEmpty()) {
            return null;
        }
        if (!DIGITS.matcher(value).matches() || value.length() > 7) {
            errors.add(label + " phải là số nguyên");
            return null;
        }
        return Integer.valueOf(value);
    }

    public static BigDecimal parseDecimal(String value, String label, List<String> errors) {
        if (value.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(value.replace(',', '.'));
        } catch (NumberFormatException numberFormatException) {
            errors.add(label + " phải là số, ví dụ 10.7769");
            return null;
        }
    }

    public static <T> T parseChoice(String value, Map<String, T> choices, String label, List<String> errors) {
        if (value.isEmpty()) {
            errors.add("Thiếu " + label);
            return null;
        }
        String normalizedValue = ExcelSheets.normalizeName(value);
        for (Map.Entry<String, T> entry : choices.entrySet()) {
            if (ExcelSheets.normalizeName(entry.getKey()).equals(normalizedValue)) {
                return entry.getValue();
            }
        }
        errors.add(label + " \"" + value + "\" không có trong danh sách");
        return null;
    }

    public static List<String> splitList(String value) {
        return Arrays.stream(value.split("[;\\n]"))
                .map(String::strip)
                .filter(part -> !part.isEmpty())
                .toList();
    }

    public static <T> List<String> violationMessages(Validator validator, T request) {
        return new ArrayList<>(validator.validate(request).stream()
                .map(ConstraintViolation::getMessage)
                .sorted()
                .toList());
    }
}
