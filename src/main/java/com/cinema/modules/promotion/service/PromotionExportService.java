package com.cinema.modules.promotion.service;

import com.cinema.common.excel.SheetImporter;
import com.cinema.common.util.BusinessZone;
import com.cinema.modules.cinema.service.interfaces.ICinemaQueryService;
import com.cinema.modules.promotion.dto.response.AdminPromotionResponse;
import com.cinema.modules.promotion.enums.PromotionState;
import com.cinema.modules.promotion.service.interfaces.IPromotionAdminService;
import com.cinema.modules.promotion.service.interfaces.IPromotionExportService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PromotionExportService implements IPromotionExportService {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final DateTimeFormatter CELL_DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final IPromotionAdminService promotionAdminService;
    private final ICinemaQueryService cinemaQueryService;
    private final SheetImporter sheetImporter;
    private final PromotionImportDefinition promotionImportDefinition;

    @Transactional(readOnly = true)
    @Override
    public byte[] exportPromotions(Long actorUserId, String keyword, PromotionState promotionState) {
        String searchKeyword = normalizeSearchText(keyword == null ? "" : keyword);
        List<AdminPromotionResponse> adminPromotionResponses = promotionAdminService.listPromotions().stream()
                .filter(adminPromotionResponse ->
                        promotionState == null || adminPromotionResponse.state() == promotionState)
                .filter(adminPromotionResponse -> normalizeSearchText(
                                adminPromotionResponse.code() + " " + adminPromotionResponse.title())
                        .contains(searchKeyword))
                .toList();
        Map<Long, String> cinemaNames = cinemaQueryService.findCinemaNames(adminPromotionResponses.stream()
                .flatMap(adminPromotionResponse -> adminPromotionResponse.allowedCinemaIds().stream())
                .collect(Collectors.toSet()));
        List<List<String>> rowValues = adminPromotionResponses.stream()
                .map(adminPromotionResponse -> toValues(adminPromotionResponse, cinemaNames))
                .toList();
        return sheetImporter.buildFilledTemplate(promotionImportDefinition, actorUserId, rowValues);
    }

    private static List<String> toValues(
            AdminPromotionResponse adminPromotionResponse, Map<Long, String> cinemaNames) {
        BigDecimal minOrderAmount = adminPromotionResponse.minOrderAmount();
        return List.of(
                adminPromotionResponse.code(),
                adminPromotionResponse.title(),
                labelOf(PromotionImportDefinition.TYPES, adminPromotionResponse.discountType()),
                toText(adminPromotionResponse.discountValue()),
                labelOf(PromotionImportDefinition.SCOPES, adminPromotionResponse.applyScope()),
                toText(adminPromotionResponse.startDate()),
                toText(adminPromotionResponse.endDate()),
                toText(adminPromotionResponse.maxDiscountAmount()),
                minOrderAmount == null || minOrderAmount.signum() == 0 ? "" : toText(minOrderAmount),
                Objects.toString(adminPromotionResponse.minTickets(), ""),
                Objects.toString(adminPromotionResponse.usageLimit(), ""),
                Objects.toString(adminPromotionResponse.maxUsesPerUser(), ""),
                joinLabels(PromotionImportDefinition.DAYS, adminPromotionResponse.applicableDays()),
                joinLabels(PromotionImportDefinition.TIERS, adminPromotionResponse.targetTiers()),
                adminPromotionResponse.allowedCinemaIds().stream()
                        .map(cinemaId -> cinemaNames.getOrDefault(cinemaId, "Rạp số " + cinemaId))
                        .sorted()
                        .collect(Collectors.joining("; ")),
                Objects.toString(adminPromotionResponse.thumbnailUrl(), ""),
                "",
                labelOf(PromotionImportDefinition.APPLICATION_MODES, adminPromotionResponse.applicationMode()),
                labelOf(PromotionImportDefinition.VISIBILITIES, adminPromotionResponse.visibility()));
    }

    private static String toText(BigDecimal amount) {
        return amount == null ? "" : amount.stripTrailingZeros().toPlainString();
    }

    private static String toText(Instant instant) {
        return CELL_DATE_FORMAT.format(BusinessZone.toLocalDate(instant));
    }

    private static <T> String labelOf(Map<String, T> choices, T choice) {
        return choices.entrySet().stream()
                .filter(entry -> entry.getValue().equals(choice))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElseThrow();
    }

    private static <T> String joinLabels(Map<String, T> choices, Collection<T> selectedChoices) {
        return choices.entrySet().stream()
                .filter(entry -> selectedChoices.contains(entry.getValue()))
                .map(Map.Entry::getKey)
                .collect(Collectors.joining("; "));
    }

    private static String normalizeSearchText(String text) {
        return DIACRITICS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD))
                .replaceAll("")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .strip();
    }
}
