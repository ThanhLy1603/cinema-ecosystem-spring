package com.cinema.modules.booking.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BookingPromotionRequest(
        @NotBlank(message = "Vui lòng nhập mã giảm giá")
        @Size(max = 50, message = "Mã giảm giá tối đa 50 ký tự")
        String code) {
}
