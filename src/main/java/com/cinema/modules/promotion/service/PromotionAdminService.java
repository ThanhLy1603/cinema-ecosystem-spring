package com.cinema.modules.promotion.service;

import com.cinema.common.exception.AppException;
import com.cinema.common.util.BusinessZone;
import com.cinema.common.util.VndFormatter;
import com.cinema.modules.audit.enums.AuditAction;
import com.cinema.modules.audit.service.PriceChangeAuditor;
import com.cinema.modules.cinema.service.interfaces.ICinemaQueryService;
import com.cinema.modules.promotion.dto.request.PromotionRequest;
import com.cinema.modules.promotion.dto.response.AdminPromotionResponse;
import com.cinema.modules.promotion.entity.Promotion;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionState;
import com.cinema.modules.promotion.enums.PromotionStatus;
import com.cinema.modules.promotion.enums.PromotionVisibility;
import com.cinema.modules.promotion.model.PromotionConditions;
import com.cinema.modules.promotion.repository.PromotionRepository;
import com.cinema.modules.promotion.service.interfaces.IPromotionAdminService;
import com.cinema.modules.promotion.util.PromotionConditionsMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PromotionAdminService implements IPromotionAdminService {

    private static final String TARGET_TYPE = "PROMOTION";
    private static final String INVALID_ERROR_CODE = "INVALID_PROMOTION";
    private static final BigDecimal MAX_PERCENT = BigDecimal.valueOf(100);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PromotionRepository promotionRepository;
    private final ICinemaQueryService cinemaQueryService;
    private final PriceChangeAuditor priceChangeAuditor;
    private final Clock clock;

    @Transactional(readOnly = true)
    @Override
    public List<AdminPromotionResponse> listPromotions() {
        Instant now = Instant.now(clock);
        return promotionRepository.findAllByOrderByIdDesc().stream()
                .map(promotion -> toAdminPromotionResponse(promotion, now))
                .toList();
    }

    @Transactional(readOnly = true)
    @Override
    public void validateNewPromotion(PromotionRequest promotionRequest) {
        validate(promotionRequest);
        if (!promotionRequest.endDate().isAfter(Instant.now(clock))) {
            throw invalid("Ngày kết thúc phải nằm trong tương lai");
        }
    }

    @Transactional(readOnly = true)
    @Override
    public void validatePromotionUpdate(Long promotionId, PromotionRequest promotionRequest) {
        validateUpdate(loadPromotion(promotionId), promotionRequest);
    }

    @Transactional
    @Override
    public AdminPromotionResponse createPromotion(PromotionRequest promotionRequest) {
        Instant now = Instant.now(clock);
        String code = normalizeCode(promotionRequest.code());
        validateNewPromotion(promotionRequest);
        if (promotionRepository.existsByCodeIgnoreCase(code)) {
            throw codeAlreadyUsed();
        }
        Promotion promotion = new Promotion();
        applyRequest(promotion, promotionRequest, code);
        Promotion savedPromotion = savePromotion(promotion);
        record(AuditAction.PROMOTION_CREATED, savedPromotion.getId(), "Tạo mã " + describe(savedPromotion));
        return toAdminPromotionResponse(savedPromotion, now);
    }

    @Transactional
    @Override
    public AdminPromotionResponse updatePromotion(Long promotionId, PromotionRequest promotionRequest) {
        Promotion promotion = loadPromotion(promotionId);
        String code = normalizeCode(promotionRequest.code());
        validateUpdate(promotion, promotionRequest);
        if (promotionRepository.existsByCodeIgnoreCaseAndIdNot(code, promotionId)) {
            throw codeAlreadyUsed();
        }
        String descriptionBefore = describe(promotion);
        applyRequest(promotion, promotionRequest, code);
        Promotion savedPromotion = savePromotion(promotion);
        String descriptionAfter = describe(savedPromotion);
        record(AuditAction.PROMOTION_UPDATED, promotionId, descriptionBefore.equals(descriptionAfter)
                ? "Cập nhật mã " + descriptionAfter
                : descriptionBefore + " → " + descriptionAfter);
        return toAdminPromotionResponse(savedPromotion, Instant.now(clock));
    }

    @Transactional
    @Override
    public AdminPromotionResponse changeStatus(Long promotionId, PromotionStatus promotionStatus) {
        Promotion promotion = loadPromotion(promotionId);
        if (promotion.getStatus() != promotionStatus) {
            promotion.setStatus(promotionStatus);
            savePromotion(promotion);
            boolean activated = promotionStatus == PromotionStatus.ACTIVE;
            record(activated ? AuditAction.PROMOTION_ACTIVATED : AuditAction.PROMOTION_DEACTIVATED, promotionId,
                    (activated ? "Bật mã " : "Tắt mã ") + promotion.getCode());
        }
        return toAdminPromotionResponse(promotion, Instant.now(clock));
    }

    @Transactional
    @Override
    public AdminPromotionResponse updateThumbnail(Long promotionId, String thumbnailUrl) {
        Promotion promotion = loadPromotion(promotionId);
        promotion.setThumbnailUrl(thumbnailUrl.trim());
        savePromotion(promotion);
        record(AuditAction.PROMOTION_UPDATED, promotionId, "Cập nhật ảnh đại diện mã " + promotion.getCode());
        return toAdminPromotionResponse(promotion, Instant.now(clock));
    }

    private void validateUpdate(Promotion promotion, PromotionRequest promotionRequest) {
        validate(promotionRequest);
        String code = normalizeCode(promotionRequest.code());
        if (promotion.getUsedCount() > 0 && !code.equalsIgnoreCase(promotion.getCode())) {
            throw invalid("Mã đã được sử dụng nên không thể đổi sang mã khác");
        }
        if (promotionRequest.usageLimit() != null && promotionRequest.usageLimit() < promotion.getUsedCount()) {
            throw invalid("Tổng lượt dùng không được nhỏ hơn " + promotion.getUsedCount() + " lượt đã dùng");
        }
    }

    private void validate(PromotionRequest promotionRequest) {
        if (promotionRequest.discountType() == DiscountType.PERCENT
                && promotionRequest.discountValue().compareTo(MAX_PERCENT) > 0) {
            throw invalid("Mức giảm theo phần trăm không quá 100");
        }
        if (!promotionRequest.endDate().isAfter(promotionRequest.startDate())) {
            throw invalid("Ngày kết thúc phải sau ngày bắt đầu");
        }
        Set<Long> allowedCinemaIds = Objects.requireNonNullElse(promotionRequest.allowedCinemaIds(), Set.<Long>of());
        if (!allowedCinemaIds.isEmpty() && !cinemaQueryService.findAllCinemaIds().containsAll(allowedCinemaIds)) {
            throw invalid("Có cụm rạp không tồn tại");
        }
    }

    private void applyRequest(Promotion promotion, PromotionRequest promotionRequest, String code) {
        promotion.setCode(code);
        promotion.setTitle(promotionRequest.title().trim());
        promotion.setThumbnailUrl(promotionRequest.thumbnailUrl() == null || promotionRequest.thumbnailUrl().isBlank()
                ? null
                : promotionRequest.thumbnailUrl().trim());
        promotion.setDiscountType(promotionRequest.discountType());
        promotion.setDiscountValue(promotionRequest.discountValue());
        promotion.setMaxDiscountAmount(promotionRequest.discountType() == DiscountType.PERCENT
                ? promotionRequest.maxDiscountAmount()
                : null);
        promotion.setMinOrderAmount(Objects.requireNonNullElse(promotionRequest.minOrderAmount(), BigDecimal.ZERO));
        promotion.setApplyScope(promotionRequest.applyScope());
        promotion.setApplicationMode(Objects.requireNonNullElse(
                promotionRequest.applicationMode(), promotion.getApplicationMode()));
        promotion.setVisibility(Objects.requireNonNullElse(promotionRequest.visibility(), promotion.getVisibility()));
        promotion.setStartDate(promotionRequest.startDate());
        promotion.setEndDate(promotionRequest.endDate());
        promotion.setUsageLimit(promotionRequest.usageLimit());
        promotion.setConditions(PromotionConditionsMapper.toMap(new PromotionConditions(
                promotionRequest.minTickets(),
                Objects.requireNonNullElse(promotionRequest.applicableDays(), Set.of()),
                Objects.requireNonNullElse(promotionRequest.allowedCinemaIds(), Set.of()),
                Objects.requireNonNullElse(promotionRequest.targetTiers(), Set.of()),
                promotionRequest.maxUsesPerUser(),
                false)));
    }

    private Promotion savePromotion(Promotion promotion) {
        try {
            return promotionRepository.saveAndFlush(promotion);
        } catch (DataIntegrityViolationException dataIntegrityViolationException) {
            throw codeAlreadyUsed();
        }
    }

    private AdminPromotionResponse toAdminPromotionResponse(Promotion promotion, Instant now) {
        PromotionConditions promotionConditions = PromotionConditionsMapper.fromMap(promotion.getConditions());
        return new AdminPromotionResponse(
                promotion.getId(),
                promotion.getCode(),
                promotion.getTitle(),
                promotion.getDiscountType(),
                promotion.getDiscountValue(),
                promotion.getMaxDiscountAmount(),
                promotion.getMinOrderAmount(),
                promotion.getApplyScope(),
                promotion.getStartDate(),
                promotion.getEndDate(),
                promotion.getUsageLimit(),
                promotion.getUsedCount(),
                promotionConditions.minTickets(),
                promotionConditions.applicableDays(),
                promotionConditions.allowedCinemaIds(),
                promotionConditions.targetTiers(),
                promotionConditions.maxUsesPerUser(),
                promotionConditions.hasUnsupportedCondition(),
                promotion.getStatus(),
                resolveState(promotion, now),
                promotion.getThumbnailUrl(),
                promotion.getApplicationMode(),
                promotion.getVisibility());
    }

    private PromotionState resolveState(Promotion promotion, Instant now) {
        if (promotion.getStatus() != PromotionStatus.ACTIVE) {
            return PromotionState.DISABLED;
        }
        if (now.isAfter(promotion.getEndDate())) {
            return PromotionState.ENDED;
        }
        if (promotion.getUsageLimit() != null && promotion.getUsedCount() >= promotion.getUsageLimit()) {
            return PromotionState.EXHAUSTED;
        }
        return now.isBefore(promotion.getStartDate()) ? PromotionState.SCHEDULED : PromotionState.RUNNING;
    }

    private String describe(Promotion promotion) {
        String discount = promotion.getDiscountType() == DiscountType.PERCENT
                ? "giảm " + promotion.getDiscountValue().stripTrailingZeros().toPlainString() + "%"
                : "giảm " + VndFormatter.format(promotion.getDiscountValue());
        return promotion.getCode() + ": " + discount + ", từ "
                + DATE_FORMATTER.format(BusinessZone.toLocalDate(promotion.getStartDate())) + " đến "
                + DATE_FORMATTER.format(BusinessZone.toLocalDate(promotion.getEndDate()))
                + ", " + (promotion.getApplicationMode() == PromotionApplicationMode.CODE
                        ? "nhập mã" : "tự áp dụng")
                + ", " + (promotion.getVisibility() == PromotionVisibility.PUBLIC
                        ? "công khai" : "riêng tư");
    }

    private void record(AuditAction auditAction, Long promotionId, String detail) {
        priceChangeAuditor.recordDetail(auditAction, null, TARGET_TYPE, promotionId, detail);
    }

    private Promotion loadPromotion(Long promotionId) {
        return promotionRepository.findById(promotionId).orElseThrow(
                () -> new AppException("Không tìm thấy mã giảm giá", HttpStatus.NOT_FOUND, "PROMOTION_NOT_FOUND"));
    }

    private static String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private static AppException invalid(String message) {
        return new AppException(message, HttpStatus.BAD_REQUEST, INVALID_ERROR_CODE);
    }

    private static AppException codeAlreadyUsed() {
        return new AppException("Mã giảm giá đã tồn tại", HttpStatus.CONFLICT, "PROMOTION_CODE_EXISTS");
    }
}
