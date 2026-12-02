package com.cinema.modules.promotion.service;

import com.cinema.common.excel.SheetImporter;
import com.cinema.common.excel.SheetImportReportResponse;
import com.cinema.common.excel.SheetImportRow;
import com.cinema.common.excel.SheetImportWorkbook;
import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.cinema.dto.response.CinemaOptionResponse;
import com.cinema.modules.cinema.service.interfaces.ICinemaQueryService;
import com.cinema.modules.media.service.interfaces.IMediaStorageService;
import com.cinema.modules.promotion.dto.response.AdminPromotionResponse;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionScope;
import com.cinema.modules.promotion.enums.PromotionState;
import com.cinema.modules.promotion.enums.PromotionStatus;
import com.cinema.modules.promotion.enums.PromotionVisibility;
import com.cinema.modules.promotion.service.interfaces.IPromotionAdminService;
import jakarta.validation.Validation;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PromotionExportServiceTest {

    @Mock
    private IPromotionAdminService promotionAdminService;

    @Mock
    private ICinemaQueryService cinemaQueryService;

    @Mock
    private IMediaStorageService mediaStorageService;

    private final SheetImporter sheetImporter = new SheetImporter(new SheetImportWorkbook());
    private PromotionImportDefinition promotionImportDefinition;
    private PromotionExportService promotionExportService;

    @BeforeEach
    void setUp() {
        promotionImportDefinition = new PromotionImportDefinition(
                promotionAdminService,
                cinemaQueryService,
                Validation.buildDefaultValidatorFactory().getValidator(),
                mediaStorageService);
        promotionExportService = new PromotionExportService(
                promotionAdminService, cinemaQueryService, sheetImporter, promotionImportDefinition);
        when(cinemaQueryService.findCinemaNames(anyCollection())).thenReturn(Map.of(3L, "Rạp A"));
    }

    private static AdminPromotionResponse adminPromotionResponse(String code, String title, PromotionState state) {
        return new AdminPromotionResponse(
                1L,
                code,
                title,
                DiscountType.PERCENT,
                new BigDecimal("10.00"),
                new BigDecimal("50000.00"),
                new BigDecimal("0.00"),
                PromotionScope.TICKET,
                Instant.parse("2026-11-30T17:00:00Z"),
                Instant.parse("2026-12-31T16:59:59Z"),
                100,
                7,
                2,
                Set.of(DayOfWeek.SUNDAY, DayOfWeek.TUESDAY),
                Set.of(3L),
                Set.of(MembershipTier.DIAMOND, MembershipTier.GOLD),
                1,
                false,
                PromotionStatus.ACTIVE,
                state,
                "https://example.com/anh.png",
                PromotionApplicationMode.AUTOMATIC,
                PromotionVisibility.PRIVATE);
    }

    @Test
    void theExportHasTheSameLayoutAsTheImportTemplate() throws IOException {
        when(promotionAdminService.listPromotions())
                .thenReturn(List.of(adminPromotionResponse("THUBA", "Thứ Ba", PromotionState.RUNNING)));

        byte[] content = promotionExportService.exportPromotions(1L, null, null);

        try (XSSFWorkbook templateWorkbook = new XSSFWorkbook(new ByteArrayInputStream(
                        sheetImporter.buildTemplate(promotionImportDefinition, 1L)));
                XSSFWorkbook exportedWorkbook = new XSSFWorkbook(new ByteArrayInputStream(content))) {
            assertEquals(sheetNames(templateWorkbook), sheetNames(exportedWorkbook));
            XSSFSheet templateSheet = templateWorkbook.getSheetAt(0);
            XSSFSheet exportedSheet = exportedWorkbook.getSheetAt(0);
            assertEquals(cellTexts(templateSheet.getRow(0)), cellTexts(exportedSheet.getRow(0)));
            assertEquals(
                    templateSheet.getDataValidations().size(), exportedSheet.getDataValidations().size());
            assertEquals(
                    templateSheet.getRow(1).getCell(0).getCellStyle().getDataFormatString(),
                    exportedSheet.getRow(1).getCell(0).getCellStyle().getDataFormatString());
        }
    }

    @Test
    void exportedPromotionsCanBeReadBackByTheImporter() {
        when(promotionAdminService.listPromotions())
                .thenReturn(List.of(adminPromotionResponse("THUBA", "Thứ Ba", PromotionState.RUNNING)));

        byte[] content = promotionExportService.exportPromotions(1L, null, null);

        List<SheetImportRow> sheetImportRows =
                new SheetImportWorkbook().read(content, promotionImportDefinition.layout(1L), 500);
        assertEquals(1, sheetImportRows.size());
        assertEquals(
                List.of("THUBA", "Thứ Ba", "Phần trăm", "10", "Tiền vé", "01/12/2026", "31/12/2026", "50000", "",
                        "2", "100", "1", "T3; CN", "Gold; Diamond", "Rạp A", "https://example.com/anh.png", "",
                        "Tự áp dụng", "Riêng tư"),
                sheetImportRows.getFirst().values());
    }

    @Test
    void anUntouchedExportHasNothingToUpdate() {
        when(promotionAdminService.listPromotions())
                .thenReturn(List.of(adminPromotionResponse("THUBA", "Thứ Ba", PromotionState.RUNNING)));
        when(cinemaQueryService.findActiveCinemaOptions())
                .thenReturn(List.of(new CinemaOptionResponse(3L, "Rạp A", "HCM")));

        byte[] content = promotionExportService.exportPromotions(1L, null, null);
        SheetImportReportResponse sheetImportReportResponse =
                sheetImporter.preview(promotionImportDefinition, 1L, content);

        assertEquals(1, sheetImportReportResponse.duplicateRows());
        assertEquals(0, sheetImportReportResponse.updatableRows());
        assertEquals(0, sheetImportReportResponse.errorRows());
    }

    @Test
    void theExportFollowsTheKeywordAndStateFilters() {
        when(promotionAdminService.listPromotions()).thenReturn(List.of(
                adminPromotionResponse("THUBA", "Thứ Ba vui vẻ", PromotionState.RUNNING),
                adminPromotionResponse("THUBA_CU", "Thứ Ba năm ngoái", PromotionState.ENDED),
                adminPromotionResponse("CUOITUAN", "Cuối tuần", PromotionState.RUNNING)));

        byte[] content = promotionExportService.exportPromotions(1L, " thu ba ", PromotionState.RUNNING);

        List<SheetImportRow> sheetImportRows =
                new SheetImportWorkbook().read(content, promotionImportDefinition.layout(1L), 500);
        assertEquals(1, sheetImportRows.size());
        assertEquals("THUBA", sheetImportRows.getFirst().value(0));
    }

    private static List<String> sheetNames(XSSFWorkbook workbook) {
        return IntStream.range(0, workbook.getNumberOfSheets())
                .mapToObj(workbook::getSheetName)
                .toList();
    }

    private static List<String> cellTexts(Row row) {
        return IntStream.range(0, row.getLastCellNum())
                .mapToObj(columnIndex -> row.getCell(columnIndex).getStringCellValue())
                .toList();
    }
}
