package com.cinema.common.excel;

public record SheetImportColumn(String header, boolean required, int width, String choiceList, boolean picture) {

    public SheetImportColumn(String header, boolean required, int width) {
        this(header, required, width, null, false);
    }

    public SheetImportColumn(String header, boolean required, int width, String choiceList) {
        this(header, required, width, choiceList, false);
    }

    public static SheetImportColumn pictures(String header, int width) {
        return new SheetImportColumn(header, false, width, null, true);
    }
}
