package com.cinema.common.excel;

import java.util.List;

public record SheetImportCheck(String name, String detail, ImportRowStatus rowStatus, List<String> errors) {

    public static SheetImportCheck valid(String name, String detail) {
        return new SheetImportCheck(name, detail, ImportRowStatus.VALID, List.of());
    }

    public static SheetImportCheck updatable(String name, String detail, String changeSummary) {
        return new SheetImportCheck(name, detail, ImportRowStatus.UPDATABLE, List.of(changeSummary));
    }

    public static SheetImportCheck duplicate(String name, String detail, String reason) {
        return new SheetImportCheck(name, detail, ImportRowStatus.DUPLICATE, List.of(reason));
    }

    public static SheetImportCheck error(String name, String detail, List<String> errors) {
        return new SheetImportCheck(name, detail, ImportRowStatus.ERROR, errors);
    }
}
