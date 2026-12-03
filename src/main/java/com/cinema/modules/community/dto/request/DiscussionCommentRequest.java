package com.cinema.modules.community.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record DiscussionCommentRequest(
        @NotNull(message = "Thiếu mã gửi bình luận") UUID requestId,
        @Positive(message = "Bình luận được trả lời không hợp lệ") Long parentId,
        @NotBlank(message = "Vui lòng nhập bình luận") @Size(max = 2000, message = "Bình luận tối đa 2.000 ký tự") String content) {
}
