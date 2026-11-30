package com.cinema.common.excel;

import com.cinema.common.exception.AppException;
import org.springframework.http.HttpStatus;

import java.util.List;

public interface SheetImportDefinition {

    int DEFAULT_MAX_ROWS = 500;

    SheetImportLayout layout(Long actorUserId);

    List<SheetImportCheck> check(Long actorUserId, List<SheetImportRow> sheetImportRows);

    void create(Long actorUserId, SheetImportRow sheetImportRow);

    default void update(Long actorUserId, SheetImportRow sheetImportRow) {
        throw new AppException("Tệp này không hỗ trợ cập nhật", HttpStatus.BAD_REQUEST, "IMPORT_UPDATE_UNSUPPORTED");
    }

    default int maxRows() {
        return DEFAULT_MAX_ROWS;
    }
}
