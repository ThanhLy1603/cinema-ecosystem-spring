package com.cinema.common.excel;

import com.cinema.common.exception.AppException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.ClientAnchor;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.Drawing;
import org.apache.poi.ss.usermodel.Name;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFPictureData;
import org.apache.poi.xssf.usermodel.XSSFShape;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;

@Component
public class SheetImportWorkbook {

    private static final String ERROR_HEADER = "Lỗi";
    private static final String GUIDE_SHEET_NAME = "Hướng dẫn";
    private static final String LIST_NAME_PREFIX = "DANH_MUC_";
    private static final int ERROR_COLUMN_WIDTH = 70;
    private static final int GUIDE_COLUMN_WIDTH = 100;
    private static final float PICTURE_ROW_HEIGHT_POINTS = 80;

    public List<SheetImportRow> read(byte[] content, SheetImportLayout sheetImportLayout, int maxRows) {
        try (InputStream inputStream = new ByteArrayInputStream(content);
                Workbook workbook = WorkbookFactory.create(inputStream)) {
            Sheet sheet = workbook.getSheet(sheetImportLayout.sheetName()) != null
                    ? workbook.getSheet(sheetImportLayout.sheetName())
                    : workbook.getSheetAt(0);
            return readRows(sheet, sheetImportLayout.columns(), maxRows);
        } catch (AppException appException) {
            throw appException;
        } catch (IOException | RuntimeException exception) {
            throw new AppException(
                    "Không đọc được tệp Excel, hãy dùng tệp mẫu định dạng .xlsx",
                    HttpStatus.BAD_REQUEST,
                    "INVALID_IMPORT_FILE");
        }
    }

    public byte[] writeTemplate(SheetImportLayout sheetImportLayout, int maxRows) {
        List<SheetImportRow> sampleRows = sheetImportLayout.sampleRows().stream()
                .map(values -> new SheetImportRow(0, values))
                .toList();
        return write(sheetImportLayout, sampleRows, Map.of(), maxRows, SheetPurpose.TEMPLATE);
    }

    public byte[] writeFilledTemplate(
            SheetImportLayout sheetImportLayout, List<SheetImportRow> sheetImportRows, int maxRows) {
        return write(sheetImportLayout, sheetImportRows, Map.of(), maxRows, SheetPurpose.FILLED_TEMPLATE);
    }

    public byte[] writeRejectedRows(
            SheetImportLayout sheetImportLayout,
            List<SheetImportRow> sheetImportRows,
            Map<Integer, List<String>> errorsByRowNumber,
            int maxRows) {
        return write(sheetImportLayout, sheetImportRows, errorsByRowNumber, maxRows, SheetPurpose.REJECTED_ROWS);
    }

    private List<SheetImportRow> readRows(Sheet sheet, List<SheetImportColumn> columns, int maxRows) {
        int[] columnIndexes = findColumnIndexes(sheet.getRow(sheet.getFirstRowNum()), columns);
        Map<Integer, List<SheetImportImage>> imagesByRowIndex = columns.stream().anyMatch(SheetImportColumn::picture)
                ? readImages(sheet)
                : Map.of();
        int lastRowIndex = Math.max(
                sheet.getLastRowNum(), imagesByRowIndex.keySet().stream().mapToInt(Integer::intValue).max().orElse(0));
        List<SheetImportRow> sheetImportRows = new ArrayList<>();
        for (int rowIndex = sheet.getFirstRowNum() + 1; rowIndex <= lastRowIndex; rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            List<SheetImportImage> images = imagesByRowIndex.getOrDefault(rowIndex, List.of());
            if (row == null && images.isEmpty()) {
                continue;
            }
            List<String> values = new ArrayList<>();
            for (int i = 0; i < columns.size(); i++) {
                values.add(readValue(row, columnIndexes[i], columns.get(i)));
            }
            boolean isBlank = images.isEmpty() && values.stream().allMatch(String::isEmpty);
            if (isBlank || ExcelSheets.isSample(values.getFirst())) {
                continue;
            }
            if (sheetImportRows.size() == maxRows) {
                throw new AppException(
                        "Mỗi lần nhập tối đa " + maxRows + " dòng, hãy tách tệp thành nhiều phần",
                        HttpStatus.BAD_REQUEST,
                        "TOO_MANY_IMPORT_ROWS");
            }
            sheetImportRows.add(new SheetImportRow(rowIndex + 1, values, images));
        }
        if (sheetImportRows.isEmpty()) {
            throw new AppException(
                    "Tệp chưa có dòng dữ liệu nào. Các dòng bắt đầu bằng [Mẫu] không được nhập",
                    HttpStatus.BAD_REQUEST,
                    "EMPTY_IMPORT_FILE");
        }
        return sheetImportRows;
    }

    private static String readValue(Row row, int columnIndex, SheetImportColumn sheetImportColumn) {
        if (row == null || columnIndex < 0) {
            return "";
        }
        Cell cell = row.getCell(columnIndex);
        if (sheetImportColumn.picture() && cell != null && cell.getCellType() == CellType.ERROR) {
            return SheetImportRow.PICTURE_INSIDE_CELL;
        }
        return ExcelSheets.readCell(cell);
    }

    private static Map<Integer, List<SheetImportImage>> readImages(Sheet sheet) {
        Map<Integer, List<SheetImportImage>> imagesByRowIndex = new HashMap<>();
        if (!(sheet instanceof XSSFSheet xssfSheet) || xssfSheet.getDrawingPatriarch() == null) {
            return imagesByRowIndex;
        }
        for (XSSFShape xssfShape : xssfSheet.getDrawingPatriarch().getShapes()) {
            if (xssfShape instanceof XSSFPicture xssfPicture && xssfPicture.getClientAnchor() != null) {
                ClientAnchor clientAnchor = xssfPicture.getClientAnchor();
                int rowIndex = clientAnchor.getRow1() + Math.max(clientAnchor.getRow2() - clientAnchor.getRow1(), 0) / 2;
                XSSFPictureData xssfPictureData = xssfPicture.getPictureData();
                imagesByRowIndex.computeIfAbsent(rowIndex, key -> new ArrayList<>()).add(new SheetImportImage(
                        xssfPictureData.getData(), xssfPictureData.suggestFileExtension().toLowerCase(Locale.ROOT)));
            }
        }
        return imagesByRowIndex;
    }

    private static void writeImages(
            Workbook workbook, Sheet sheet, int rowIndex, int columnIndex, List<SheetImportImage> images) {
        Drawing<?> drawing = sheet.getDrawingPatriarch() == null
                ? sheet.createDrawingPatriarch()
                : sheet.getDrawingPatriarch();
        for (SheetImportImage sheetImportImage : images) {
            int pictureType = sheetImportImage.extension().equals("png")
                    ? Workbook.PICTURE_TYPE_PNG
                    : Workbook.PICTURE_TYPE_JPEG;
            ClientAnchor clientAnchor = workbook.getCreationHelper().createClientAnchor();
            clientAnchor.setCol1(columnIndex);
            clientAnchor.setRow1(rowIndex);
            clientAnchor.setCol2(columnIndex + 1);
            clientAnchor.setRow2(rowIndex + 1);
            drawing.createPicture(clientAnchor, workbook.addPicture(sheetImportImage.content(), pictureType));
        }
    }

    private int[] findColumnIndexes(Row headerRow, List<SheetImportColumn> columns) {
        int[] columnIndexes = new int[columns.size()];
        List<String> missingHeaders = new ArrayList<>();
        for (int i = 0; i < columns.size(); i++) {
            columnIndexes[i] = findColumnIndex(headerRow, columns.get(i).header());
            if (columnIndexes[i] < 0 && columns.get(i).required()) {
                missingHeaders.add(columns.get(i).header());
            }
        }
        if (!missingHeaders.isEmpty()) {
            throw new AppException(
                    "Tệp thiếu cột: " + String.join(", ", missingHeaders) + ". Hãy dùng tệp mẫu",
                    HttpStatus.BAD_REQUEST,
                    "INVALID_IMPORT_TEMPLATE");
        }
        return columnIndexes;
    }

    private static int findColumnIndex(Row headerRow, String header) {
        if (headerRow != null) {
            for (Cell cell : headerRow) {
                if (ExcelSheets.normalizeHeader(ExcelSheets.readCell(cell))
                        .equals(ExcelSheets.normalizeHeader(header))) {
                    return cell.getColumnIndex();
                }
            }
        }
        return -1;
    }

    private byte[] write(
            SheetImportLayout sheetImportLayout,
            List<SheetImportRow> sheetImportRows,
            Map<Integer, List<String>> errorsByRowNumber,
            int maxRows,
            SheetPurpose sheetPurpose) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
                ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream()) {
            ExcelStyles excelStyles = ExcelSheets.createStyles(workbook);
            Sheet dataSheet = writeDataSheet(
                    workbook, excelStyles, sheetImportLayout, sheetImportRows, errorsByRowNumber, maxRows, sheetPurpose);
            for (SheetReferenceList sheetReferenceList : sheetImportLayout.referenceLists()) {
                writeReferenceSheet(workbook, excelStyles, sheetReferenceList);
            }
            addChoiceValidations(workbook, dataSheet, sheetImportLayout, sheetImportRows.size() + maxRows);
            writeGuideSheet(workbook, excelStyles, sheetImportLayout.guideLines());
            workbook.write(byteArrayOutputStream);
            return byteArrayOutputStream.toByteArray();
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }
    }

    private static Sheet writeDataSheet(
            Workbook workbook,
            ExcelStyles excelStyles,
            SheetImportLayout sheetImportLayout,
            List<SheetImportRow> sheetImportRows,
            Map<Integer, List<String>> errorsByRowNumber,
            int maxRows,
            SheetPurpose sheetPurpose) {
        boolean hasErrorColumn = sheetPurpose == SheetPurpose.REJECTED_ROWS;
        CellStyle rowCellStyle = sheetPurpose == SheetPurpose.TEMPLATE ? excelStyles.sample() : excelStyles.data();
        Sheet sheet = workbook.createSheet(sheetImportLayout.sheetName());
        List<SheetImportColumn> columns = sheetImportLayout.columns();
        Row headerRow = sheet.createRow(0);
        for (int i = 0; i < columns.size(); i++) {
            Cell headerCell = headerRow.createCell(i);
            headerCell.setCellValue(
                    ExcelSheets.headerText(columns.get(i).header(), columns.get(i).required(), excelStyles));
            headerCell.setCellStyle(excelStyles.header());
            sheet.setColumnWidth(i, columns.get(i).width() * 256);
            sheet.setDefaultColumnStyle(i, excelStyles.input());
        }
        if (hasErrorColumn) {
            Cell errorHeaderCell = headerRow.createCell(columns.size());
            errorHeaderCell.setCellValue(ERROR_HEADER);
            errorHeaderCell.setCellStyle(excelStyles.header());
            sheet.setColumnWidth(columns.size(), ERROR_COLUMN_WIDTH * 256);
        }
        int pictureColumnIndex = IntStream.range(0, columns.size())
                .filter(columnIndex -> columns.get(columnIndex).picture())
                .findFirst()
                .orElse(-1);
        int rowIndex = 1;
        for (SheetImportRow sheetImportRow : sheetImportRows) {
            Row row = sheet.createRow(rowIndex++);
            writeRow(row, columns.size(), sheetImportRow, rowCellStyle);
            if (pictureColumnIndex >= 0) {
                row.setHeightInPoints(PICTURE_ROW_HEIGHT_POINTS);
                writeImages(workbook, sheet, rowIndex - 1, pictureColumnIndex, sheetImportRow.images());
            }
            if (hasErrorColumn) {
                Cell errorCell = row.createCell(columns.size());
                errorCell.setCellValue(String.join(". ",
                        errorsByRowNumber.getOrDefault(sheetImportRow.rowNumber(), List.of())));
                errorCell.setCellStyle(excelStyles.data());
            }
        }
        if (!hasErrorColumn) {
            SheetImportRow blankSheetImportRow = new SheetImportRow(0, List.of());
            while (rowIndex <= sheetImportRows.size() + maxRows) {
                Row blankRow = sheet.createRow(rowIndex++);
                writeRow(blankRow, columns.size(), blankSheetImportRow, excelStyles.data());
                if (pictureColumnIndex >= 0) {
                    blankRow.setHeightInPoints(PICTURE_ROW_HEIGHT_POINTS);
                }
            }
        }
        sheet.createFreezePane(0, 1);
        return sheet;
    }

    private static void writeRow(Row row, int columnCount, SheetImportRow sheetImportRow, CellStyle cellStyle) {
        String[] values = new String[columnCount];
        for (int i = 0; i < columnCount; i++) {
            values[i] = sheetImportRow.value(i);
        }
        ExcelSheets.writeCells(row, cellStyle, values);
    }

    private static void writeReferenceSheet(
            Workbook workbook, ExcelStyles excelStyles, SheetReferenceList sheetReferenceList) {
        Sheet sheet = workbook.createSheet(sheetReferenceList.name());
        sheet.setColumnWidth(0, 8 * 256);
        sheet.setColumnWidth(1, 50 * 256);
        ExcelSheets.writeCells(sheet.createRow(0), excelStyles.header(), "STT", sheetReferenceList.name());
        int rowIndex = 1;
        for (String value : sheetReferenceList.values()) {
            ExcelSheets.writeCells(sheet.createRow(rowIndex), excelStyles.data(), String.valueOf(rowIndex), value);
            rowIndex++;
        }
    }

    private static void addChoiceValidations(
            Workbook workbook, Sheet dataSheet, SheetImportLayout sheetImportLayout, int lastRowIndex) {
        List<SheetImportColumn> columns = sheetImportLayout.columns();
        DataValidationHelper dataValidationHelper = dataSheet.getDataValidationHelper();
        for (int i = 0; i < columns.size(); i++) {
            String choiceList = columns.get(i).choiceList();
            if (choiceList == null) {
                continue;
            }
            int valueCount = sheetImportLayout.referenceLists().stream()
                    .filter(sheetReferenceList -> sheetReferenceList.name().equals(choiceList))
                    .findFirst()
                    .orElseThrow()
                    .values()
                    .size();
            if (valueCount == 0) {
                continue;
            }
            Name definedName = workbook.createName();
            definedName.setNameName(LIST_NAME_PREFIX + i);
            definedName.setRefersToFormula("'" + choiceList.replace("'", "''") + "'!$B$2:$B$" + (valueCount + 1));
            DataValidation dataValidation = dataValidationHelper.createValidation(
                    dataValidationHelper.createFormulaListConstraint(LIST_NAME_PREFIX + i),
                    new CellRangeAddressList(1, lastRowIndex, i, i));
            dataValidation.createErrorBox("Giá trị không hợp lệ", "Hãy chọn trong danh sách xổ xuống.");
            dataValidation.setShowErrorBox(true);
            dataSheet.addValidationData(dataValidation);
        }
    }

    private static void writeGuideSheet(Workbook workbook, ExcelStyles excelStyles, List<String> guideLines) {
        Sheet sheet = workbook.createSheet(GUIDE_SHEET_NAME);
        sheet.setColumnWidth(0, GUIDE_COLUMN_WIDTH * 256);
        ExcelSheets.writeCells(sheet.createRow(0), excelStyles.header(), "Cách nhập");
        int rowIndex = 1;
        for (String guideLine : guideLines) {
            ExcelSheets.writeCells(sheet.createRow(rowIndex++), excelStyles.data(), guideLine);
        }
    }

    private enum SheetPurpose {
        TEMPLATE,
        FILLED_TEMPLATE,
        REJECTED_ROWS
    }
}
