package com.cinema.common.excel;

import com.cinema.common.exception.AppException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class SheetImporter {

    private static final String UPDATE_NOT_REQUESTED_REASON = "Đã có, chưa chọn cập nhật";

    private final SheetImportWorkbook sheetImportWorkbook;

    public byte[] buildTemplate(SheetImportDefinition sheetImportDefinition, Long actorUserId) {
        return sheetImportWorkbook.writeTemplate(
                sheetImportDefinition.layout(actorUserId), sheetImportDefinition.maxRows());
    }

    public String templateFilename(SheetImportDefinition sheetImportDefinition, Long actorUserId) {
        return sheetImportDefinition.layout(actorUserId).templateFilename();
    }

    public byte[] buildFilledTemplate(
            SheetImportDefinition sheetImportDefinition, Long actorUserId, List<List<String>> rowValues) {
        return sheetImportWorkbook.writeFilledTemplate(
                sheetImportDefinition.layout(actorUserId),
                rowValues.stream().map(values -> new SheetImportRow(0, values)).toList(),
                sheetImportDefinition.maxRows());
    }

    public SheetImportReportResponse preview(
            SheetImportDefinition sheetImportDefinition, Long actorUserId, byte[] content) {
        List<SheetImportRow> sheetImportRows = read(sheetImportDefinition, actorUserId, content);
        return SheetImportReportResponse.of(analyze(sheetImportDefinition, actorUserId, sheetImportRows));
    }

    public SheetImportReportResponse importRows(
            SheetImportDefinition sheetImportDefinition, Long actorUserId, byte[] content) {
        return importRows(sheetImportDefinition, actorUserId, content, false);
    }

    public SheetImportReportResponse importRows(
            SheetImportDefinition sheetImportDefinition,
            Long actorUserId,
            byte[] content,
            boolean updateExisting) {
        List<SheetImportRow> sheetImportRows = read(sheetImportDefinition, actorUserId, content);
        List<SheetImportRowResponse> checkedRowResponses = analyze(sheetImportDefinition, actorUserId, sheetImportRows);
        List<SheetImportRowResponse> sheetImportRowResponses = new ArrayList<>();
        for (int i = 0; i < sheetImportRows.size(); i++) {
            sheetImportRowResponses.add(applyRow(
                    sheetImportDefinition,
                    actorUserId,
                    sheetImportRows.get(i),
                    checkedRowResponses.get(i),
                    updateExisting));
        }
        return SheetImportReportResponse.of(sheetImportRowResponses);
    }

    public byte[] exportRows(
            SheetImportDefinition sheetImportDefinition,
            Long actorUserId,
            byte[] content,
            Collection<Integer> rowNumbers) {
        List<SheetImportRow> sheetImportRows = read(sheetImportDefinition, actorUserId, content);
        Map<Integer, List<String>> errorsByRowNumber = new HashMap<>();
        analyze(sheetImportDefinition, actorUserId, sheetImportRows).forEach(sheetImportRowResponse ->
                errorsByRowNumber.put(sheetImportRowResponse.rowNumber(), sheetImportRowResponse.errors()));
        return sheetImportWorkbook.writeRejectedRows(
                sheetImportDefinition.layout(actorUserId),
                sheetImportRows.stream()
                        .filter(sheetImportRow -> rowNumbers.contains(sheetImportRow.rowNumber()))
                        .toList(),
                errorsByRowNumber,
                sheetImportDefinition.maxRows());
    }

    private List<SheetImportRow> read(
            SheetImportDefinition sheetImportDefinition, Long actorUserId, byte[] content) {
        return sheetImportWorkbook.read(
                content, sheetImportDefinition.layout(actorUserId), sheetImportDefinition.maxRows());
    }

    private List<SheetImportRowResponse> analyze(
            SheetImportDefinition sheetImportDefinition, Long actorUserId, List<SheetImportRow> sheetImportRows) {
        List<SheetImportCheck> sheetImportChecks = sheetImportDefinition.check(actorUserId, sheetImportRows);
        List<SheetImportRowResponse> sheetImportRowResponses = new ArrayList<>();
        for (int i = 0; i < sheetImportRows.size(); i++) {
            SheetImportCheck sheetImportCheck = sheetImportChecks.get(i);
            sheetImportRowResponses.add(new SheetImportRowResponse(
                    sheetImportRows.get(i).rowNumber(),
                    sheetImportCheck.name(),
                    sheetImportCheck.detail(),
                    sheetImportCheck.rowStatus(),
                    sheetImportCheck.errors()));
        }
        return sheetImportRowResponses;
    }

    private static SheetImportRowResponse applyRow(
            SheetImportDefinition sheetImportDefinition,
            Long actorUserId,
            SheetImportRow sheetImportRow,
            SheetImportRowResponse sheetImportRowResponse,
            boolean updateExisting) {
        return switch (sheetImportRowResponse.rowStatus()) {
            case VALID -> save(
                    sheetImportRowResponse,
                    ImportRowStatus.CREATED,
                    () -> sheetImportDefinition.create(actorUserId, sheetImportRow));
            case UPDATABLE -> updateExisting
                    ? save(
                            sheetImportRowResponse,
                            ImportRowStatus.UPDATED,
                            () -> sheetImportDefinition.update(actorUserId, sheetImportRow))
                    : withResult(
                            sheetImportRowResponse,
                            ImportRowStatus.DUPLICATE,
                            List.of(UPDATE_NOT_REQUESTED_REASON));
            default -> sheetImportRowResponse;
        };
    }

    private static SheetImportRowResponse save(
            SheetImportRowResponse sheetImportRowResponse, ImportRowStatus savedRowStatus, Runnable saveAction) {
        try {
            saveAction.run();
        } catch (AppException appException) {
            return withResult(sheetImportRowResponse, ImportRowStatus.ERROR, List.of(appException.getMessage()));
        }
        return withResult(sheetImportRowResponse, savedRowStatus, sheetImportRowResponse.errors());
    }

    private static SheetImportRowResponse withResult(
            SheetImportRowResponse sheetImportRowResponse, ImportRowStatus importRowStatus, List<String> errors) {
        return new SheetImportRowResponse(
                sheetImportRowResponse.rowNumber(),
                sheetImportRowResponse.name(),
                sheetImportRowResponse.detail(),
                importRowStatus,
                errors);
    }
}
