package com.cinema.common.excel;

import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SheetImportWorkbookTest {

    private final SheetImportWorkbook sheetImportWorkbook = new SheetImportWorkbook();

    private final SheetImportLayout sheetImportLayout = new SheetImportLayout(
            "Dữ liệu",
            List.of(
                    new SheetImportColumn("Loại", true, 20, "Danh mục loại"),
                    new SheetImportColumn("Ngày", true, 20),
                    new SheetImportColumn("Giờ", true, 20),
                    new SheetImportColumn("Rỗng", false, 20, "Danh mục rỗng")),
            List.of(List.of(ExcelSheets.SAMPLE_PREFIX + " A", "01/01/2026", "09:00", "")),
            List.of(
                    new SheetReferenceList("Danh mục loại", List.of("A", "B")),
                    new SheetReferenceList("Danh mục rỗng", List.of())),
            List.of("Hướng dẫn"),
            "mau.xlsx");

    @Test
    void templateAddsADropDownOnlyForColumnsWithChoices() throws IOException {
        byte[] template = sheetImportWorkbook.writeTemplate(sheetImportLayout, 10);

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(template))) {
            List<? extends DataValidation> dataValidations = workbook.getSheet("Dữ liệu").getDataValidations();
            assertEquals(1, dataValidations.size());
            assertEquals("'Danh mục loại'!$B$2:$B$3", workbook.getName("DANH_MUC_0").getRefersToFormula());
        }
    }

    @Test
    void readsDateAndTimeCellsThatExcelConvertedToNumbers() throws IOException {
        byte[] content;
        try (XSSFWorkbook workbook = new XSSFWorkbook(
                        new ByteArrayInputStream(sheetImportWorkbook.writeTemplate(sheetImportLayout, 10)));
                ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream()) {
            Row row = workbook.getSheetAt(0).getRow(2);
            row.getCell(0).setCellValue("A");
            var dateCellStyle = workbook.createCellStyle();
            dateCellStyle.setDataFormat((short) 14);
            row.getCell(1).setCellValue(DateUtil.getExcelDate(LocalDate.of(2026, 12, 25).atStartOfDay()));
            row.getCell(1).setCellStyle(dateCellStyle);
            var timeCellStyle = workbook.createCellStyle();
            timeCellStyle.setDataFormat((short) 20);
            row.getCell(2).setCellValue(19.5 / 24);
            row.getCell(2).setCellStyle(timeCellStyle);
            workbook.write(byteArrayOutputStream);
            content = byteArrayOutputStream.toByteArray();
        }

        List<SheetImportRow> sheetImportRows = sheetImportWorkbook.read(content, sheetImportLayout, 10);

        assertEquals(List.of("A", "25/12/2026", "19:30", ""), sheetImportRows.getFirst().values());
    }

    @Test
    void picturesFollowTheirRowAndSurviveTheRejectedRowsFile() {
        SheetImportLayout pictureLayout = new SheetImportLayout(
                "Dữ liệu",
                List.of(new SheetImportColumn("Mã", true, 20), SheetImportColumn.pictures("Ảnh chèn", 30)),
                List.of(),
                List.of(),
                List.of("Hướng dẫn"),
                "mau.xlsx");
        SheetImportImage sheetImportImage = new SheetImportImage(new byte[] {9, 8, 7}, "png");

        byte[] content = sheetImportWorkbook.writeRejectedRows(
                pictureLayout,
                List.of(
                        new SheetImportRow(2, List.of("A", ""), List.of()),
                        new SheetImportRow(3, List.of("B", ""), List.of(sheetImportImage))),
                java.util.Map.of(),
                10);
        List<SheetImportRow> sheetImportRows = sheetImportWorkbook.read(content, pictureLayout, 10);

        assertEquals(0, sheetImportRows.get(0).images().size());
        assertEquals("png", sheetImportRows.get(1).images().getFirst().extension());
        org.junit.jupiter.api.Assertions.assertArrayEquals(
                sheetImportImage.content(), sheetImportRows.get(1).images().getFirst().content());
    }
}
