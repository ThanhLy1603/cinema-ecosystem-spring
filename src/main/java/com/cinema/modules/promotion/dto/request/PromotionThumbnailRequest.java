package com.cinema.modules.promotion.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PromotionThumbnailRequest(
        @NotBlank(message = "Vui lòng chọn ảnh")
        @Size(max = 500, message = "Đường dẫn ảnh tối đa 500 ký tự")
        @Pattern(regexp = "^https://\\S+$", message = "Ảnh phải là đường dẫn bắt đầu bằng https://")
        String thumbnailUrl) {
}
