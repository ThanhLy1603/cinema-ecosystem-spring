package com.cinema.common.excel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class SheetNameChecks {

    private static final String UNCHANGED_REASON = "Đã có, dữ liệu không đổi";

    private final Set<String> existingKeys = new HashSet<>();
    private final Map<String, Integer> rowNumbersByKey = new HashMap<>();
    private final String existingReason;

    public SheetNameChecks(Collection<String> existingNames, String existingReason) {
        existingNames.forEach(existingName -> existingKeys.add(ExcelSheets.normalizeName(existingName)));
        this.existingReason = existingReason;
    }

    public static <T> Map<String, T> uniqueByName(Collection<T> items, Function<T, String> nameOf) {
        Map<String, List<T>> itemsByName = items.stream()
                .collect(Collectors.groupingBy(item -> ExcelSheets.normalizeName(nameOf.apply(item))));
        Map<String, T> uniqueItemsByName = new HashMap<>();
        itemsByName.forEach((name, sameNameItems) -> {
            if (sameNameItems.size() == 1) {
                uniqueItemsByName.put(name, sameNameItems.getFirst());
            }
        });
        return uniqueItemsByName;
    }

    public SheetImportCheck checkExisting(
            SheetImportRow sheetImportRow,
            String key,
            String name,
            String detail,
            List<String> errors,
            SheetChanges sheetChanges) {
        if (!errors.isEmpty()) {
            return SheetImportCheck.error(name, detail, new ArrayList<>(errors));
        }
        Integer firstRowNumber =
                rowNumbersByKey.putIfAbsent(ExcelSheets.normalizeName(key), sheetImportRow.rowNumber());
        if (firstRowNumber != null) {
            return SheetImportCheck.duplicate(name, detail, "Trùng với dòng " + firstRowNumber);
        }
        return sheetChanges.isEmpty()
                ? SheetImportCheck.duplicate(name, detail, UNCHANGED_REASON)
                : SheetImportCheck.updatable(name, detail, sheetChanges.summary());
    }

    public SheetImportCheck check(
            SheetImportRow sheetImportRow, String key, String name, String detail, List<String> errors) {
        if (!errors.isEmpty()) {
            return SheetImportCheck.error(name, detail, new ArrayList<>(errors));
        }
        String normalizedKey = ExcelSheets.normalizeName(key);
        if (existingKeys.contains(normalizedKey)) {
            return SheetImportCheck.duplicate(name, detail, existingReason);
        }
        Integer firstRowNumber = rowNumbersByKey.putIfAbsent(normalizedKey, sheetImportRow.rowNumber());
        return firstRowNumber == null
                ? SheetImportCheck.valid(name, detail)
                : SheetImportCheck.duplicate(name, detail, "Trùng với dòng " + firstRowNumber);
    }
}
