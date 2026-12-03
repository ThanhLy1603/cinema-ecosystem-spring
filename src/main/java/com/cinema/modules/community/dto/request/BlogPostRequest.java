package com.cinema.modules.community.dto.request;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record BlogPostRequest(
        @NotBlank(message = "Vui lòng nhập tiêu đề") @Size(max = 255, message = "Tiêu đề tối đa 255 ký tự") String title,
        @Size(max = 600, message = "Tóm tắt tối đa 600 ký tự") String summary,
        @Size(max = 2048, message = "URL ảnh bìa tối đa 2048 ký tự") String thumbnailUrl,
        @NotNull(message = "Vui lòng cung cấp nội dung bài viết") JsonNode content) {
}
