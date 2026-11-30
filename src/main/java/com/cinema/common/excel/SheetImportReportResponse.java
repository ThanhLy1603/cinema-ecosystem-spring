package com.cinema.common.excel;

import java.util.List;

public record SheetImportReportResponse(
        int totalRows,
        int validRows,
        int updatableRows,
        int duplicateRows,
        int errorRows,
        int createdRows,
        int updatedRows,
        List<SheetImportRowResponse> rows) {

    public static SheetImportReportResponse of(List<SheetImportRowResponse> sheetImportRowResponses) {
        return new SheetImportReportResponse(
                sheetImportRowResponses.size(),
                count(sheetImportRowResponses, ImportRowStatus.VALID),
                count(sheetImportRowResponses, ImportRowStatus.UPDATABLE),
                count(sheetImportRowResponses, ImportRowStatus.DUPLICATE),
                count(sheetImportRowResponses, ImportRowStatus.ERROR),
                count(sheetImportRowResponses, ImportRowStatus.CREATED),
                count(sheetImportRowResponses, ImportRowStatus.UPDATED),
                sheetImportRowResponses);
    }

    private static int count(List<SheetImportRowResponse> sheetImportRowResponses, ImportRowStatus importRowStatus) {
        return (int) sheetImportRowResponses.stream()
                .filter(sheetImportRowResponse -> sheetImportRowResponse.rowStatus() == importRowStatus)
                .count();
    }
}
