package com.cinema.common.excel;

import java.util.List;

public record SheetImportRow(int rowNumber, List<String> values, List<SheetImportImage> images) {

    public static final String PICTURE_INSIDE_CELL = "#PICTURE_INSIDE_CELL";

    public SheetImportRow(int rowNumber, List<String> values) {
        this(rowNumber, values, List.of());
    }

    public String value(int columnIndex) {
        return columnIndex < values.size() ? values.get(columnIndex) : "";
    }
}
