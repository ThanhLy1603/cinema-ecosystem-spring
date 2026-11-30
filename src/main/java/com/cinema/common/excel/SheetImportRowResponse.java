package com.cinema.common.excel;

import java.util.List;

public record SheetImportRowResponse(
        int rowNumber, String name, String detail, ImportRowStatus rowStatus, List<String> errors) {
}
