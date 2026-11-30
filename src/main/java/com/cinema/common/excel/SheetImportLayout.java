package com.cinema.common.excel;

import java.util.List;

public record SheetImportLayout(
        String sheetName,
        List<SheetImportColumn> columns,
        List<List<String>> sampleRows,
        List<SheetReferenceList> referenceLists,
        List<String> guideLines,
        String templateFilename) {
}
