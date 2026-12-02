package com.cinema.modules.promotion.service;

import com.cinema.common.excel.ImportRowStatus;
import com.cinema.common.excel.SheetImportCheck;
import com.cinema.common.excel.SheetImportImage;
import com.cinema.modules.media.enums.MediaPurpose;
import com.cinema.modules.media.service.interfaces.IMediaStorageService;
import com.cinema.common.excel.SheetImportRow;
import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.cinema.dto.response.CinemaOptionResponse;
import com.cinema.modules.cinema.service.interfaces.ICinemaQueryService;
import com.cinema.modules.promotion.dto.request.PromotionRequest;
import com.cinema.modules.promotion.dto.response.AdminPromotionResponse;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionScope;
import com.cinema.modules.promotion.enums.PromotionState;
import com.cinema.modules.promotion.enums.PromotionStatus;
import com.cinema.modules.promotion.enums.PromotionVisibility;
import com.cinema.modules.promotion.service.interfaces.IPromotionAdminService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PromotionImportDefinitionTest {

    @Mock
    private IPromotionAdminService promotionAdminService;

    @Mock
    private ICinemaQueryService cinemaQueryService;

    @Mock
    private IMediaStorageService mediaStorageService;

    private PromotionImportDefinition promotionImportDefinition;

    @BeforeEach
    void setUp() {
        promotionImportDefinition = new PromotionImportDefinition(
                promotionAdminService, cinemaQueryService, Validation.buildDefaultValidatorFactory().getValidator(),
                mediaStorageService);
        lenient().when(cinemaQueryService.findActiveCinemaOptions())
                .thenReturn(List.of(new CinemaOptionResponse(3L, "Rạp A", "HCM")));
    }

    private SheetImportRow row(int rowNumber, String code, String type, String value, String day, String cinema) {
        return new SheetImportRow(rowNumber, List.of(code, "Tên", type, value, "Tiền vé", "01/12/2026", "31/12/2026",
                "50.000", "100000", "2", "100", "1", day, "gold; Diamond", cinema));
    }

    @Test
    void aRowBecomesAPromotionRequestWithVietnamDayBoundaries() {
        promotionImportDefinition.create(1L, row(2, "THUBA", "phần trăm", "10%", "T3, CN", "rạp a"));

        ArgumentCaptor<PromotionRequest> promotionRequestCaptor = ArgumentCaptor.forClass(PromotionRequest.class);
        verify(promotionAdminService).createPromotion(promotionRequestCaptor.capture());
        PromotionRequest promotionRequest = promotionRequestCaptor.getValue();
        assertEquals(DiscountType.PERCENT, promotionRequest.discountType());
        assertEquals(new BigDecimal("10"), promotionRequest.discountValue());
        assertEquals(PromotionScope.TICKET, promotionRequest.applyScope());
        assertEquals(new BigDecimal("50000"), promotionRequest.maxDiscountAmount());
        assertEquals(Instant.parse("2026-11-30T17:00:00Z"), promotionRequest.startDate());
        assertEquals(Instant.parse("2026-12-31T16:59:59Z"), promotionRequest.endDate());
        assertEquals(Set.of(DayOfWeek.TUESDAY, DayOfWeek.SUNDAY), promotionRequest.applicableDays());
        assertEquals(Set.of(MembershipTier.GOLD, MembershipTier.DIAMOND), promotionRequest.targetTiers());
        assertEquals(Set.of(3L), promotionRequest.allowedCinemaIds());
    }

    @Test
    void checkReportsBadValuesAndRepeatedCodes() {
        List<SheetImportCheck> sheetImportChecks = promotionImportDefinition.check(1L, List.of(
                row(2, "AAA", "Phần trăm", "10", "", ""),
                row(3, "aaa", "Phần trăm", "10", "", ""),
                row(4, "BBB", "Tặng quà", "abc", "T9", "Rạp lạ")));

        assertEquals(ImportRowStatus.VALID, sheetImportChecks.get(0).rowStatus());
        assertEquals(ImportRowStatus.DUPLICATE, sheetImportChecks.get(1).rowStatus());
        assertEquals(ImportRowStatus.ERROR, sheetImportChecks.get(2).rowStatus());
        assertEquals(4, sheetImportChecks.get(2).errors().size());
        assertTrue(sheetImportChecks.get(2).errors().contains("Cụm rạp \"Rạp lạ\" không có trong danh sách"));
    }

    @Test
    void aPercentThatIsNotAWholeNumberIsRejectedInsteadOfBeingMisread() {
        List<SheetImportCheck> sheetImportChecks = promotionImportDefinition.check(1L, List.of(
                row(2, "P01", "Phần trăm", "7.5", "", ""),
                row(3, "P02", "Phần trăm", "7,5%", "", ""),
                row(4, "P03", "Phần trăm", "0.1", "", ""),
                row(5, "P04", "Phần trăm", "10 %", "", "")));

        for (SheetImportCheck sheetImportCheck : sheetImportChecks.subList(0, 3)) {
            assertEquals(
                    List.of("Mức giảm theo phần trăm phải là số nguyên từ 1 đến 100"), sheetImportCheck.errors());
        }
        assertEquals(ImportRowStatus.VALID, sheetImportChecks.get(3).rowStatus());
    }

    private static AdminPromotionResponse existingPromotion(boolean hasUnsupportedCondition) {
        return new AdminPromotionResponse(
                9L,
                "CU10",
                "Tên",
                DiscountType.PERCENT,
                new BigDecimal("10.00"),
                null,
                new BigDecimal("0.00"),
                PromotionScope.ORDER,
                Instant.parse("2026-11-30T17:00:00Z"),
                Instant.parse("2026-12-31T16:59:00Z"),
                null,
                3,
                null,
                Set.of(),
                Set.of(),
                Set.of(),
                null,
                hasUnsupportedCondition,
                PromotionStatus.ACTIVE,
                PromotionState.RUNNING,
                "https://cdn/old.png",
                PromotionApplicationMode.AUTOMATIC,
                PromotionVisibility.PRIVATE);
    }

    private SheetImportRow existingRow(String title, String url, SheetImportImage... sheetImportImages) {
        return new SheetImportRow(
                2,
                List.of("cu10", title, "Phần trăm", "10", "Cả đơn", "01/12/2026", "31/12/2026", "", "", "", "", "", "",
                        "", "", url, ""),
                List.of(sheetImportImages));
    }

    @Test
    void anExistingCodeIsSkippedWhenNothingChangedAndUpdatableOtherwise() {
        when(promotionAdminService.listPromotions()).thenReturn(List.of(existingPromotion(false)));

        List<SheetImportCheck> sheetImportChecks = List.of(
                promotionImportDefinition.check(1L, List.of(existingRow("Tên", "https://cdn/old.png"))).getFirst(),
                promotionImportDefinition.check(1L, List.of(existingRow("Tên", ""))).getFirst(),
                promotionImportDefinition.check(1L, List.of(existingRow("Tên mới", "https://cdn/new.png"))).getFirst());

        assertEquals(ImportRowStatus.DUPLICATE, sheetImportChecks.get(0).rowStatus());
        assertEquals(ImportRowStatus.DUPLICATE, sheetImportChecks.get(1).rowStatus());
        assertEquals(ImportRowStatus.UPDATABLE, sheetImportChecks.get(2).rowStatus());
        assertEquals(List.of("Thay đổi: Tên chương trình, Ảnh đại diện"), sheetImportChecks.get(2).errors());
        verify(promotionAdminService, never()).validateNewPromotion(any());
    }

    @Test
    void anInsertedPictureOnlyReplacesTheThumbnailEvenWithUnreadableConditions() {
        SheetImportImage sheetImportImage = new SheetImportImage(new byte[] {1, 2, 3}, "png");
        when(promotionAdminService.listPromotions()).thenReturn(List.of(existingPromotion(true)));
        when(mediaStorageService.isConfigured()).thenReturn(true);
        when(mediaStorageService.uploadImage(MediaPurpose.PROMOTION_THUMBNAIL, sheetImportImage.content(), "cu10.png"))
                .thenReturn("https://cdn/uploaded.png");
        SheetImportRow sheetImportRow = existingRow("Tên", "https://cdn/old.png", sheetImportImage);

        SheetImportCheck sheetImportCheck = promotionImportDefinition.check(1L, List.of(sheetImportRow)).getFirst();
        promotionImportDefinition.update(1L, sheetImportRow);

        assertEquals(ImportRowStatus.UPDATABLE, sheetImportCheck.rowStatus());
        verify(promotionAdminService).updateThumbnail(9L, "https://cdn/uploaded.png");
        verify(promotionAdminService, never()).updatePromotion(any(), any());
    }

    @Test
    void changedFieldsAreSavedWhileUnchangedDatesAndImageAreKept() {
        when(promotionAdminService.listPromotions()).thenReturn(List.of(existingPromotion(false)));

        promotionImportDefinition.update(1L, existingRow("Tên mới", ""));

        ArgumentCaptor<PromotionRequest> promotionRequestCaptor = ArgumentCaptor.forClass(PromotionRequest.class);
        verify(promotionAdminService).updatePromotion(eq(9L), promotionRequestCaptor.capture());
        PromotionRequest promotionRequest = promotionRequestCaptor.getValue();
        assertEquals("Tên mới", promotionRequest.title());
        assertEquals(Instant.parse("2026-12-31T16:59:00Z"), promotionRequest.endDate());
        assertEquals("https://cdn/old.png", promotionRequest.thumbnailUrl());
    }

    private SheetImportRow pictureRow(String code, String url, SheetImportImage... sheetImportImages) {
        return new SheetImportRow(
                2,
                List.of(code, "Tên", "Phần trăm", "10", "Cả đơn", "01/12/2026", "31/12/2026", "", "", "", "", "", "",
                        "", "", url, ""),
                List.of(sheetImportImages));
    }

    @Test
    void anInsertedPictureIsUploadedOnlyWhenTheRowIsCreatedAndWinsOverTheLink() {
        SheetImportImage sheetImportImage = new SheetImportImage(new byte[] {1, 2, 3}, "png");
        when(mediaStorageService.isConfigured()).thenReturn(true);
        when(mediaStorageService.uploadImage(MediaPurpose.PROMOTION_THUMBNAIL, sheetImportImage.content(), "ANH.png"))
                .thenReturn("https://cdn/uploaded.png");
        SheetImportRow sheetImportRow = pictureRow("ANH", "https://cdn/link.png", sheetImportImage);

        SheetImportCheck sheetImportCheck = promotionImportDefinition.check(1L, List.of(sheetImportRow)).getFirst();

        assertEquals(ImportRowStatus.VALID, sheetImportCheck.rowStatus());
        assertEquals("Tên · có ảnh", sheetImportCheck.detail());
        verify(mediaStorageService, never()).uploadImage(any(), any(), any());

        promotionImportDefinition.create(1L, sheetImportRow);

        ArgumentCaptor<PromotionRequest> promotionRequestCaptor = ArgumentCaptor.forClass(PromotionRequest.class);
        verify(promotionAdminService).createPromotion(promotionRequestCaptor.capture());
        assertEquals("https://cdn/uploaded.png", promotionRequestCaptor.getValue().thumbnailUrl());
    }

    @Test
    void unusablePicturesAreReportedBeforeAnythingIsUploaded() {
        SheetImportImage gif = new SheetImportImage(new byte[] {1}, "gif");
        SheetImportImage png = new SheetImportImage(new byte[] {1}, "png");

        List<SheetImportCheck> sheetImportChecks = promotionImportDefinition.check(1L, List.of(
                pictureRow("A01", "http://khong-an-toan"),
                pictureRow("A02", "", png, png),
                pictureRow("A03", "", gif)));

        assertTrue(sheetImportChecks.stream().allMatch(item -> item.rowStatus() == ImportRowStatus.ERROR));
        assertTrue(sheetImportChecks.get(2).errors().contains("Chưa cấu hình kho ảnh nên không nhận được ảnh chèn"));
        verify(mediaStorageService, never()).uploadImage(any(), any(), any());
    }
}
