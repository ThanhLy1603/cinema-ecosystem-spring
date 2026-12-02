package com.cinema.modules.promotion.service;

import com.cinema.common.excel.ExcelSheets;
import com.cinema.common.excel.ImportRowStatus;
import com.cinema.common.excel.SheetImportCheck;
import com.cinema.common.excel.SheetImportColumn;
import com.cinema.common.excel.SheetImportDefinition;
import com.cinema.common.excel.SheetImportImage;
import com.cinema.common.excel.SheetImportLayout;
import com.cinema.common.excel.SheetImportRow;
import com.cinema.common.excel.SheetNameChecks;
import com.cinema.common.excel.SheetReferenceList;
import com.cinema.common.excel.SheetValues;
import com.cinema.common.exception.AppException;
import com.cinema.common.util.BusinessZone;
import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.cinema.dto.response.CinemaOptionResponse;
import com.cinema.modules.cinema.service.interfaces.ICinemaQueryService;
import com.cinema.modules.media.enums.MediaPurpose;
import com.cinema.modules.media.service.interfaces.IMediaStorageService;
import com.cinema.modules.promotion.dto.request.PromotionRequest;
import com.cinema.modules.promotion.dto.request.PromotionThumbnailRequest;
import com.cinema.modules.promotion.dto.response.AdminPromotionResponse;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionScope;
import com.cinema.modules.promotion.enums.PromotionVisibility;
import com.cinema.modules.promotion.service.interfaces.IPromotionAdminService;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class PromotionImportDefinition implements SheetImportDefinition {

    private static final String SHEET_NAME = "Mã khuyến mãi";
    private static final String TYPE_LIST = "Loại giảm";
    private static final String SCOPE_LIST = "Trừ vào";
    private static final String CINEMA_LIST = "Cụm rạp";
    private static final String APPLICATION_MODE_LIST = "Cách áp dụng";
    private static final String VISIBILITY_LIST = "Hiển thị";
    private static final Pattern WHOLE_PERCENT = Pattern.compile("\\d{1,3}");
    private static final LocalTime END_OF_DAY = LocalTime.of(23, 59, 59);
    private static final int THUMBNAIL_URL_COLUMN = 15;
    private static final int PICTURE_COLUMN = 16;
    private static final int APPLICATION_MODE_COLUMN = 17;
    private static final int VISIBILITY_COLUMN = 18;
    private static final String UNCHANGED_REASON = "Mã đã có, dữ liệu không đổi";
    private static final String CHANGE_PREFIX = "Thay đổi: ";
    private static final String UNSUPPORTED_CONDITION_ERROR =
            "Mã có điều kiện không đọc được nên chỉ cập nhật được ảnh, hãy sửa điều kiện trên trang";
    private static final Set<String> PICTURE_EXTENSIONS = Set.of("png", "jpg", "jpeg");
    static final Map<String, DiscountType> TYPES = ordered(
            "Phần trăm", DiscountType.PERCENT, "Số tiền", DiscountType.FIXED_AMOUNT);
    static final Map<String, PromotionScope> SCOPES = ordered(
            "Cả đơn", PromotionScope.ORDER, "Tiền vé", PromotionScope.TICKET, "Bắp nước", PromotionScope.FNB);
    static final Map<String, PromotionApplicationMode> APPLICATION_MODES = ordered(
            "Nhập mã", PromotionApplicationMode.CODE, "Tự áp dụng", PromotionApplicationMode.AUTOMATIC);
    static final Map<String, PromotionVisibility> VISIBILITIES = ordered(
            "Công khai", PromotionVisibility.PUBLIC, "Riêng tư", PromotionVisibility.PRIVATE);
    static final Map<String, MembershipTier> TIERS = ordered(
            "Star", MembershipTier.STAR, "Gold", MembershipTier.GOLD, "Diamond", MembershipTier.DIAMOND);
    static final Map<String, DayOfWeek> DAYS = days();

    private final IPromotionAdminService promotionAdminService;
    private final ICinemaQueryService cinemaQueryService;
    private final Validator validator;
    private final IMediaStorageService mediaStorageService;

    @Override
    public SheetImportLayout layout(Long actorUserId) {
        return new SheetImportLayout(
                SHEET_NAME,
                List.of(
                        new SheetImportColumn("Mã giảm giá", true, 20),
                        new SheetImportColumn("Tên chương trình", true, 36),
                        new SheetImportColumn("Loại giảm", true, 16, TYPE_LIST),
                        new SheetImportColumn("Mức giảm", true, 14),
                        new SheetImportColumn("Trừ vào", true, 14, SCOPE_LIST),
                        new SheetImportColumn("Từ ngày", true, 16),
                        new SheetImportColumn("Đến ngày", true, 16),
                        new SheetImportColumn("Giảm tối đa", false, 16),
                        new SheetImportColumn("Đơn tối thiểu", false, 18),
                        new SheetImportColumn("Số vé tối thiểu", false, 18),
                        new SheetImportColumn("Tổng lượt dùng", false, 18),
                        new SheetImportColumn("Lượt mỗi khách", false, 18),
                        new SheetImportColumn("Ngày chiếu", false, 18),
                        new SheetImportColumn("Hạng thành viên", false, 20),
                        new SheetImportColumn("Cụm rạp", false, 36),
                        new SheetImportColumn("Đường dẫn ảnh", false, 40),
                        SheetImportColumn.pictures("Ảnh chèn", 30),
                        new SheetImportColumn(APPLICATION_MODE_LIST, false, 18, APPLICATION_MODE_LIST),
                        new SheetImportColumn(VISIBILITY_LIST, false, 18, VISIBILITY_LIST)),
                List.of(
                        List.of(ExcelSheets.SAMPLE_PREFIX + " THUBA10", "Thứ Ba vui vẻ", "Phần trăm", "10", "Tiền vé",
                                "01/12/2026", "31/12/2026", "50000", "100000", "2", "100", "1", "T3", "Gold", "", "", "",
                                "Nhập mã", "Công khai"),
                        List.of(ExcelSheets.SAMPLE_PREFIX + " GIAM30K", "Giảm 30 nghìn", "Số tiền", "30000", "Cả đơn",
                                "01/12/2026", "31/01/2027", "", "", "", "", "", "T7; CN", "", "", "", "",
                                "Nhập mã", "Riêng tư")),
                List.of(
                        new SheetReferenceList(TYPE_LIST, List.copyOf(TYPES.keySet())),
                        new SheetReferenceList(SCOPE_LIST, List.copyOf(SCOPES.keySet())),
                        new SheetReferenceList(APPLICATION_MODE_LIST, List.copyOf(APPLICATION_MODES.keySet())),
                        new SheetReferenceList(VISIBILITY_LIST, List.copyOf(VISIBILITIES.keySet())),
                        new SheetReferenceList(CINEMA_LIST, cinemas().stream().map(CinemaOptionResponse::name).toList()),
                        new SheetReferenceList("Mã đang có", List.copyOf(existingCodes()))),
                List.of(
                        "Mỗi dòng ở sheet Mã khuyến mãi là một mã, tối đa 500 dòng mỗi lần.",
                        "Cột có dấu (*) màu đỏ là bắt buộc. Mã gồm chữ không dấu, số, gạch nối, gạch dưới.",
                        "Ngày nhập theo dạng ngày/tháng/năm. Mã có hiệu lực trọn ngày đầu và ngày cuối.",
                        "Loại giảm và Trừ vào chọn trong danh sách xổ xuống.",
                        "Mức giảm theo phần trăm nhập số nguyên từ 1 đến 100. Theo số tiền nhập số đồng.",
                        "Ngày chiếu nhập T2 đến T7 hoặc CN, cách nhau bằng dấu chấm phẩy. Để trống là mọi ngày.",
                        "Hạng thành viên nhập Star, Gold, Diamond, cách nhau bằng dấu chấm phẩy.",
                        "Cụm rạp ghi đúng tên ở sheet Cụm rạp, nhiều rạp cách nhau bằng dấu chấm phẩy.",
                        "Ảnh đại diện tỉ lệ 16:9, tối đa 3 MB. Dán link https ở cột Đường dẫn ảnh,",
                        "hoặc dùng Chèn, Ảnh, Đặt trên ô rồi kéo ảnh vào ô Ảnh chèn cùng dòng. Chỉ nhận PNG và JPG.",
                        "Không dùng kiểu Đặt trong ô. Nếu có cả hai thì hệ thống dùng ảnh chèn. Cả tệp tối đa 10 MB.",
                        "Mã đã có chỉ được cập nhật khi bạn đánh dấu ô cập nhật lúc nhập.",
                        "Mã mới mặc định là Nhập mã và Công khai khi bỏ trống hai cột cấu hình tương ứng.",
                        "Khi cập nhật, ô trống giữ nguyên ảnh, cách áp dụng và hiển thị. Các ô tùy chọn khác sẽ bị xóa.",
                        "Dòng bắt đầu bằng [Mẫu] chỉ để tham khảo."),
                "mau-nhap-ma-khuyen-mai.xlsx");
    }

    @Override
    public List<SheetImportCheck> check(Long actorUserId, List<SheetImportRow> sheetImportRows) {
        Map<String, AdminPromotionResponse> existingPromotions = existingPromotionsByCode();
        SheetNameChecks sheetNameChecks = new SheetNameChecks(List.of(), UNCHANGED_REASON);
        return sheetImportRows.stream()
                .map(sheetImportRow -> checkRow(sheetNameChecks, existingPromotions, sheetImportRow))
                .toList();
    }

    @Override
    public void create(Long actorUserId, SheetImportRow sheetImportRow) {
        String thumbnailUrl = resolveThumbnailUrl(sheetImportRow);
        promotionAdminService.createPromotion(
                toPromotionRequest(sheetImportRow, thumbnailUrl, null, new ArrayList<>()));
    }

    @Override
    public void update(Long actorUserId, SheetImportRow sheetImportRow) {
        AdminPromotionResponse existingAdminPromotionResponse =
                existingPromotionsByCode().get(ExcelSheets.normalizeName(sheetImportRow.value(0)));
        if (existingAdminPromotionResponse == null) {
            throw new AppException("Không tìm thấy mã giảm giá", HttpStatus.NOT_FOUND, "PROMOTION_NOT_FOUND");
        }
        PromotionRequest promotionRequest =
                toPromotionRequest(sheetImportRow, "", existingAdminPromotionResponse, new ArrayList<>());
        boolean imageChanged = isImageChanged(sheetImportRow, existingAdminPromotionResponse);
        String thumbnailUrl = imageChanged
                ? resolveThumbnailUrl(sheetImportRow)
                : existingAdminPromotionResponse.thumbnailUrl();
        if (changedFields(existingAdminPromotionResponse, promotionRequest).isEmpty()) {
            if (imageChanged) {
                promotionAdminService.updateThumbnail(existingAdminPromotionResponse.id(), thumbnailUrl);
            }
            return;
        }
        promotionAdminService.updatePromotion(
                existingAdminPromotionResponse.id(),
                mergeWithExisting(existingAdminPromotionResponse, promotionRequest, thumbnailUrl));
    }

    private SheetImportCheck checkRow(
            SheetNameChecks sheetNameChecks,
            Map<String, AdminPromotionResponse> existingPromotions,
            SheetImportRow sheetImportRow) {
        String code = sheetImportRow.value(0);
        AdminPromotionResponse existingAdminPromotionResponse =
                existingPromotions.get(ExcelSheets.normalizeName(code));
        List<String> errors = new ArrayList<>();
        validatePictures(sheetImportRow, errors);
        PromotionRequest promotionRequest = toPromotionRequest(
                sheetImportRow, thumbnailLink(sheetImportRow), existingAdminPromotionResponse, errors);
        List<String> changes = new ArrayList<>();
        if (errors.isEmpty()) {
            if (existingAdminPromotionResponse == null) {
                validateNewRow(promotionRequest, errors);
            } else {
                changes = changedFields(existingAdminPromotionResponse, promotionRequest);
                boolean imageChanged = isImageChanged(sheetImportRow, existingAdminPromotionResponse);
                validateUpdatedRow(
                        sheetImportRow, existingAdminPromotionResponse, promotionRequest, changes, errors);
                if (imageChanged) {
                    changes.add("Ảnh đại diện");
                }
            }
        }
        boolean hasPicture = !sheetImportRow.images().isEmpty()
                || !sheetImportRow.value(THUMBNAIL_URL_COLUMN).isEmpty();
        String detail = sheetImportRow.value(1) + (hasPicture ? " · có ảnh" : "");
        SheetImportCheck sheetImportCheck = sheetNameChecks.check(sheetImportRow, code, code, detail, errors);
        if (existingAdminPromotionResponse == null || sheetImportCheck.rowStatus() != ImportRowStatus.VALID) {
            return sheetImportCheck;
        }
        return changes.isEmpty()
                ? SheetImportCheck.duplicate(code, detail, UNCHANGED_REASON)
                : SheetImportCheck.updatable(code, detail, CHANGE_PREFIX + String.join(", ", changes));
    }

    private void validateNewRow(PromotionRequest promotionRequest, List<String> errors) {
        errors.addAll(SheetValues.violationMessages(validator, promotionRequest));
        if (errors.isEmpty()) {
            try {
                promotionAdminService.validateNewPromotion(promotionRequest);
            } catch (AppException appException) {
                errors.add(appException.getMessage());
            }
        }
    }

    private void validateUpdatedRow(
            SheetImportRow sheetImportRow,
            AdminPromotionResponse existingAdminPromotionResponse,
            PromotionRequest promotionRequest,
            List<String> changedFields,
            List<String> errors) {
        boolean imageChanged = isImageChanged(sheetImportRow, existingAdminPromotionResponse);
        if (changedFields.isEmpty()) {
            if (imageChanged && sheetImportRow.images().isEmpty()) {
                errors.addAll(SheetValues.violationMessages(
                        validator, new PromotionThumbnailRequest(thumbnailLink(sheetImportRow))));
            }
            return;
        }
        if (existingAdminPromotionResponse.hasUnsupportedCondition()) {
            errors.add(UNSUPPORTED_CONDITION_ERROR);
            return;
        }
        PromotionRequest mergedPromotionRequest = mergeWithExisting(
                existingAdminPromotionResponse,
                promotionRequest,
                imageChanged ? thumbnailLink(sheetImportRow) : existingAdminPromotionResponse.thumbnailUrl());
        errors.addAll(SheetValues.violationMessages(validator, mergedPromotionRequest));
        if (errors.isEmpty()) {
            try {
                promotionAdminService.validatePromotionUpdate(
                        existingAdminPromotionResponse.id(), mergedPromotionRequest);
            } catch (AppException appException) {
                errors.add(appException.getMessage());
            }
        }
    }

    private static String thumbnailLink(SheetImportRow sheetImportRow) {
        return sheetImportRow.images().isEmpty() ? sheetImportRow.value(THUMBNAIL_URL_COLUMN) : "";
    }

    private static boolean isImageChanged(
            SheetImportRow sheetImportRow, AdminPromotionResponse existingAdminPromotionResponse) {
        String thumbnailUrl = sheetImportRow.value(THUMBNAIL_URL_COLUMN);
        return !sheetImportRow.images().isEmpty()
                || !thumbnailUrl.isEmpty() && !thumbnailUrl.equals(existingAdminPromotionResponse.thumbnailUrl());
    }

    private String resolveThumbnailUrl(SheetImportRow sheetImportRow) {
        if (sheetImportRow.images().isEmpty()) {
            return sheetImportRow.value(THUMBNAIL_URL_COLUMN);
        }
        SheetImportImage sheetImportImage = sheetImportRow.images().getFirst();
        return mediaStorageService.uploadImage(
                MediaPurpose.PROMOTION_THUMBNAIL,
                sheetImportImage.content(),
                sheetImportRow.value(0) + "." + sheetImportImage.extension());
    }

    private static List<String> changedFields(
            AdminPromotionResponse existingAdminPromotionResponse, PromotionRequest promotionRequest) {
        List<String> changedFields = new ArrayList<>();
        String existingTitle = Normalizer.normalize(existingAdminPromotionResponse.title(), Normalizer.Form.NFC).strip();
        addWhen(changedFields, !existingTitle.equals(promotionRequest.title()), "Tên chương trình");
        addWhen(changedFields,
                existingAdminPromotionResponse.discountType() != promotionRequest.discountType(), "Loại giảm");
        addWhen(changedFields,
                !isSameAmount(existingAdminPromotionResponse.discountValue(), promotionRequest.discountValue()),
                "Mức giảm");
        addWhen(changedFields,
                existingAdminPromotionResponse.applyScope() != promotionRequest.applyScope(), "Trừ vào");
        addWhen(changedFields,
                promotionRequest.applicationMode() != null
                        && existingAdminPromotionResponse.applicationMode() != promotionRequest.applicationMode(),
                APPLICATION_MODE_LIST);
        addWhen(changedFields,
                promotionRequest.visibility() != null
                        && existingAdminPromotionResponse.visibility() != promotionRequest.visibility(),
                VISIBILITY_LIST);
        addWhen(changedFields,
                !isSameDate(existingAdminPromotionResponse.startDate(), promotionRequest.startDate()), "Từ ngày");
        addWhen(changedFields,
                !isSameDate(existingAdminPromotionResponse.endDate(), promotionRequest.endDate()), "Đến ngày");
        addWhen(changedFields,
                !isSameAmount(
                        existingAdminPromotionResponse.maxDiscountAmount(),
                        promotionRequest.discountType() == DiscountType.PERCENT
                                ? promotionRequest.maxDiscountAmount()
                                : null),
                "Giảm tối đa");
        addWhen(changedFields,
                !isSameAmount(
                        Objects.requireNonNullElse(existingAdminPromotionResponse.minOrderAmount(), BigDecimal.ZERO),
                        Objects.requireNonNullElse(promotionRequest.minOrderAmount(), BigDecimal.ZERO)),
                "Đơn tối thiểu");
        addWhen(changedFields,
                !Objects.equals(existingAdminPromotionResponse.minTickets(), promotionRequest.minTickets()),
                "Số vé tối thiểu");
        addWhen(changedFields,
                !Objects.equals(existingAdminPromotionResponse.usageLimit(), promotionRequest.usageLimit()),
                "Tổng lượt dùng");
        addWhen(changedFields,
                !Objects.equals(existingAdminPromotionResponse.maxUsesPerUser(), promotionRequest.maxUsesPerUser()),
                "Lượt mỗi khách");
        addWhen(changedFields,
                !existingAdminPromotionResponse.applicableDays().equals(promotionRequest.applicableDays()),
                "Ngày chiếu");
        addWhen(changedFields,
                !existingAdminPromotionResponse.targetTiers().equals(promotionRequest.targetTiers()),
                "Hạng thành viên");
        addWhen(changedFields,
                !existingAdminPromotionResponse.allowedCinemaIds().equals(promotionRequest.allowedCinemaIds()),
                "Cụm rạp");
        return changedFields;
    }

    private static void addWhen(List<String> changedFields, boolean isChanged, String label) {
        if (isChanged) {
            changedFields.add(label);
        }
    }

    private static boolean isSameAmount(BigDecimal existingAmount, BigDecimal requestedAmount) {
        return existingAmount == null || requestedAmount == null
                ? existingAmount == requestedAmount
                : existingAmount.compareTo(requestedAmount) == 0;
    }

    private static boolean isSameDate(Instant existingInstant, Instant requestedInstant) {
        return BusinessZone.toLocalDate(existingInstant).equals(BusinessZone.toLocalDate(requestedInstant));
    }

    private static PromotionRequest mergeWithExisting(
            AdminPromotionResponse existingAdminPromotionResponse,
            PromotionRequest promotionRequest,
            String thumbnailUrl) {
        return new PromotionRequest(
                promotionRequest.code(),
                promotionRequest.title(),
                promotionRequest.discountType(),
                promotionRequest.discountValue(),
                promotionRequest.maxDiscountAmount(),
                promotionRequest.minOrderAmount(),
                promotionRequest.applyScope(),
                isSameDate(existingAdminPromotionResponse.startDate(), promotionRequest.startDate())
                        ? existingAdminPromotionResponse.startDate()
                        : promotionRequest.startDate(),
                isSameDate(existingAdminPromotionResponse.endDate(), promotionRequest.endDate())
                        ? existingAdminPromotionResponse.endDate()
                        : promotionRequest.endDate(),
                promotionRequest.usageLimit(),
                promotionRequest.minTickets(),
                promotionRequest.applicableDays(),
                promotionRequest.allowedCinemaIds(),
                promotionRequest.targetTiers(),
                promotionRequest.maxUsesPerUser(),
                thumbnailUrl,
                promotionRequest.applicationMode(),
                promotionRequest.visibility());
    }

    private void validatePictures(SheetImportRow sheetImportRow, List<String> errors) {
        if (SheetImportRow.PICTURE_INSIDE_CELL.equals(sheetImportRow.value(PICTURE_COLUMN))) {
            errors.add("Ảnh đang đặt trong ô, hãy chèn lại kiểu Đặt trên ô");
            return;
        }
        List<SheetImportImage> sheetImportImages = sheetImportRow.images();
        if (sheetImportImages.isEmpty()) {
            return;
        }
        if (sheetImportImages.size() > 1) {
            errors.add("Mỗi dòng chỉ được chèn một ảnh");
            return;
        }
        SheetImportImage sheetImportImage = sheetImportImages.getFirst();
        if (!PICTURE_EXTENSIONS.contains(sheetImportImage.extension())) {
            errors.add("Ảnh chèn phải là PNG hoặc JPG");
        }
        if (sheetImportImage.content().length > MediaPurpose.PROMOTION_THUMBNAIL.getMaxFileSizeBytes()) {
            errors.add("Ảnh tối đa 3 MB");
        }
        if (!mediaStorageService.isConfigured()) {
            errors.add("Chưa cấu hình kho ảnh nên không nhận được ảnh chèn");
        }
    }

    private PromotionRequest toPromotionRequest(
            SheetImportRow sheetImportRow,
            String thumbnailUrl,
            AdminPromotionResponse existingAdminPromotionResponse,
            List<String> errors) {
        DiscountType discountType = SheetValues.parseChoice(sheetImportRow.value(2), TYPES, "Loại giảm", errors);
        BigDecimal discountValue = parseDiscountValue(sheetImportRow.value(3), discountType, errors);
        PromotionScope promotionScope = SheetValues.parseChoice(sheetImportRow.value(4), SCOPES, "Trừ vào", errors);
        LocalDate fromDate = SheetValues.parseDate(sheetImportRow.value(5), "Từ ngày", errors);
        LocalDate toDate = SheetValues.parseDate(sheetImportRow.value(6), "Đến ngày", errors);
        return new PromotionRequest(
                sheetImportRow.value(0),
                sheetImportRow.value(1),
                discountType,
                discountValue,
                SheetValues.parseAmount(sheetImportRow.value(7), "Giảm tối đa", errors),
                SheetValues.parseAmount(sheetImportRow.value(8), "Đơn tối thiểu", errors),
                promotionScope,
                fromDate == null ? null : BusinessZone.startOfDay(fromDate),
                toDate == null ? null : BusinessZone.toInstant(toDate, END_OF_DAY),
                SheetValues.parseCount(sheetImportRow.value(10), "Tổng lượt dùng", errors),
                SheetValues.parseCount(sheetImportRow.value(9), "Số vé tối thiểu", errors),
                parseChoices(sheetImportRow.value(12).replace(",", ";"), DAYS, "Ngày chiếu", errors),
                parseCinemaIds(sheetImportRow.value(14), existingAdminPromotionResponse, errors),
                parseChoices(sheetImportRow.value(13).replace(",", ";"), TIERS, "Hạng thành viên", errors),
                SheetValues.parseCount(sheetImportRow.value(11), "Lượt mỗi khách", errors),
                thumbnailUrl,
                parseOptionalChoice(sheetImportRow.value(APPLICATION_MODE_COLUMN), APPLICATION_MODES,
                        APPLICATION_MODE_LIST, errors),
                parseOptionalChoice(sheetImportRow.value(VISIBILITY_COLUMN), VISIBILITIES, VISIBILITY_LIST, errors));
    }

    private static <T> T parseOptionalChoice(String value, Map<String, T> choices, String label, List<String> errors) {
        return value.isEmpty() ? null : SheetValues.parseChoice(value, choices, label, errors);
    }

    private static BigDecimal parseDiscountValue(String value, DiscountType discountType, List<String> errors) {
        if (discountType != DiscountType.PERCENT) {
            return SheetValues.parseAmount(value, "Mức giảm", errors);
        }
        String percentText = value.replace("%", "").strip();
        if (percentText.isEmpty()) {
            return null;
        }
        if (!WHOLE_PERCENT.matcher(percentText).matches()) {
            errors.add("Mức giảm theo phần trăm phải là số nguyên từ 1 đến 100");
            return null;
        }
        return new BigDecimal(percentText);
    }

    private static <T> Set<T> parseChoices(String value, Map<String, T> choices, String label, List<String> errors) {
        Set<T> parsedChoices = new LinkedHashSet<>();
        for (String part : SheetValues.splitList(value)) {
            T choice = SheetValues.parseChoice(part, choices, label, errors);
            if (choice != null) {
                parsedChoices.add(choice);
            }
        }
        return parsedChoices;
    }

    private Set<Long> parseCinemaIds(
            String value, AdminPromotionResponse existingAdminPromotionResponse, List<String> errors) {
        List<String> names = SheetValues.splitList(value);
        Set<Long> cinemaIds = new LinkedHashSet<>();
        if (names.isEmpty()) {
            return cinemaIds;
        }
        Map<String, Long> cinemaIdsByName = new LinkedHashMap<>();
        cinemas().forEach(cinemaOptionResponse ->
                cinemaIdsByName.put(cinemaOptionResponse.name(), cinemaOptionResponse.id()));
        if (existingAdminPromotionResponse != null) {
            cinemaQueryService.findCinemaNames(existingAdminPromotionResponse.allowedCinemaIds())
                    .forEach((cinemaId, name) -> cinemaIdsByName.putIfAbsent(name, cinemaId));
        }
        for (String name : names) {
            Long cinemaId = SheetValues.parseChoice(name, cinemaIdsByName, "Cụm rạp", errors);
            if (cinemaId != null) {
                cinemaIds.add(cinemaId);
            }
        }
        return cinemaIds;
    }

    private List<CinemaOptionResponse> cinemas() {
        return cinemaQueryService.findActiveCinemaOptions();
    }

    private Map<String, AdminPromotionResponse> existingPromotionsByCode() {
        return promotionAdminService.listPromotions().stream()
                .collect(Collectors.toMap(
                        adminPromotionResponse -> ExcelSheets.normalizeName(adminPromotionResponse.code()),
                        Function.identity()));
    }

    private List<String> existingCodes() {
        return promotionAdminService.listPromotions().stream().map(AdminPromotionResponse::code).toList();
    }

    private static <T> Map<String, T> ordered(String firstKey, T firstValue, String secondKey, T secondValue) {
        Map<String, T> choices = new LinkedHashMap<>();
        choices.put(firstKey, firstValue);
        choices.put(secondKey, secondValue);
        return choices;
    }

    private static <T> Map<String, T> ordered(
            String firstKey, T firstValue, String secondKey, T secondValue, String thirdKey, T thirdValue) {
        Map<String, T> choices = ordered(firstKey, firstValue, secondKey, secondValue);
        choices.put(thirdKey, thirdValue);
        return choices;
    }

    private static Map<String, DayOfWeek> days() {
        Map<String, DayOfWeek> choices = new LinkedHashMap<>();
        List<String> labels = List.of("T2", "T3", "T4", "T5", "T6", "T7", "CN");
        for (int i = 0; i < labels.size(); i++) {
            choices.put(labels.get(i), DayOfWeek.of(i + 1));
        }
        return choices;
    }
}
