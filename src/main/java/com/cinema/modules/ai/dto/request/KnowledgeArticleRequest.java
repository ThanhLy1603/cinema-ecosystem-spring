package com.cinema.modules.ai.dto.request;

import com.cinema.modules.ai.enums.KnowledgeCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record KnowledgeArticleRequest(
        @NotNull(message = "Vui lòng chọn nhóm tri thức") KnowledgeCategory category,
        @NotBlank(message = "Vui lòng nhập tiêu đề") @Size(max = 255, message = "Tiêu đề tối đa 255 ký tự") String title,
        @NotBlank(message = "Vui lòng nhập nội dung") @Size(max = 6000, message = "Nội dung tối đa 6000 ký tự") String content,
        @NotNull(message = "Vui lòng chọn trạng thái") Boolean active,
        Long version) {
}
