package com.cinema.modules.booking.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record BookingPointsRequest(
        @NotNull(message = "Vui lòng nhập số điểm muốn đổi")
        @Min(value = 100, message = "Đổi tối thiểu 100 điểm")
        Integer points) {
}
