package com.cinema.modules.promotion.dto.request;

import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionScope;
import com.cinema.modules.promotion.enums.PromotionVisibility;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.Set;

public record PromotionRequest(
        @NotBlank(message = "Vui lòng nhập mã giảm giá")
        @Size(min = 3, max = 50, message = "Mã giảm giá từ 3 đến 50 ký tự")
        @Pattern(regexp = "^\\s*[A-Za-z0-9_-]+\\s*$", message = "Mã chỉ gồm chữ không dấu, số, gạch nối và gạch dưới")
        String code,

        @NotBlank(message = "Vui lòng nhập tên chương trình")
        @Size(max = 255, message = "Tên chương trình tối đa 255 ký tự")
        String title,

        @NotNull(message = "Vui lòng chọn loại giảm giá")
        DiscountType discountType,

        @NotNull(message = "Vui lòng nhập mức giảm")
        @DecimalMin(value = "1", message = "Mức giảm tối thiểu là 1")
        @DecimalMax(value = "10000000", message = "Mức giảm tối đa 10.000.000")
        @Digits(integer = 8, fraction = 2, message = "Mức giảm không hợp lệ")
        BigDecimal discountValue,

        @DecimalMin(value = "1", message = "Mức giảm tối đa phải lớn hơn 0")
        @DecimalMax(value = "10000000", message = "Mức giảm tối đa không quá 10.000.000")
        @Digits(integer = 8, fraction = 2, message = "Mức giảm tối đa không hợp lệ")
        BigDecimal maxDiscountAmount,

        @DecimalMin(value = "0", message = "Đơn tối thiểu không được âm")
        @DecimalMax(value = "10000000", message = "Đơn tối thiểu không quá 10.000.000")
        @Digits(integer = 8, fraction = 2, message = "Đơn tối thiểu không hợp lệ")
        BigDecimal minOrderAmount,

        @NotNull(message = "Vui lòng chọn phần tiền được giảm")
        PromotionScope applyScope,

        @NotNull(message = "Vui lòng chọn ngày bắt đầu")
        Instant startDate,

        @NotNull(message = "Vui lòng chọn ngày kết thúc")
        Instant endDate,

        @Min(value = 1, message = "Tổng lượt dùng tối thiểu là 1")
        @Max(value = 1000000, message = "Tổng lượt dùng tối đa 1.000.000")
        Integer usageLimit,

        @Min(value = 1, message = "Số vé tối thiểu từ 1")
        @Max(value = 8, message = "Số vé tối thiểu không quá 8")
        Integer minTickets,

        Set<@NotNull(message = "Ngày áp dụng không hợp lệ") DayOfWeek> applicableDays,

        @Size(max = 200, message = "Tối đa 200 cụm rạp")
        Set<@NotNull(message = "Cụm rạp không hợp lệ") Long> allowedCinemaIds,

        Set<@NotNull(message = "Hạng thành viên không hợp lệ") MembershipTier> targetTiers,

        @Min(value = 1, message = "Lượt mỗi khách tối thiểu là 1")
        @Max(value = 1000, message = "Lượt mỗi khách tối đa 1.000")
        Integer maxUsesPerUser,

        @Size(max = 500, message = "Đường dẫn ảnh tối đa 500 ký tự")
        @Pattern(regexp = "^(https://\\S+)?$", message = "Ảnh phải là đường dẫn bắt đầu bằng https://")
        String thumbnailUrl,

        PromotionApplicationMode applicationMode,

        PromotionVisibility visibility) {
}
