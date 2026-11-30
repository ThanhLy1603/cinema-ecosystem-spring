package com.cinema.modules.cinema.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record SeatTypeSurchargeRequest(
        @NotNull(message = "Vui lòng nhập mức phụ thu")
        @DecimalMin(value = "0", message = "Mức phụ thu không được âm")
        @DecimalMax(value = "10000000", message = "Mức phụ thu tối đa 10.000.000 VNĐ")
        @Digits(integer = 8, fraction = 2, message = "Mức phụ thu không hợp lệ")
        BigDecimal defaultSurcharge) {
}
