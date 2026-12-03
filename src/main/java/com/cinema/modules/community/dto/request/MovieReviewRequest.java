package com.cinema.modules.community.dto.request;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record MovieReviewRequest(
        @NotNull(message = "Vui lòng chấm điểm phim")
        @Min(value = 1, message = "Điểm đánh giá phải từ 1 đến 10")
        @Max(value = 10, message = "Điểm đánh giá phải từ 1 đến 10")
        @Digits(integer = 2, fraction = 0, message = "Điểm đánh giá phải là số nguyên từ 1 đến 10")
        BigDecimal rating,

        @NotBlank(message = "Vui lòng nhập nhận xét")
        @Size(max = 2000, message = "Nhận xét tối đa 2000 ký tự")
        String content) {
}
