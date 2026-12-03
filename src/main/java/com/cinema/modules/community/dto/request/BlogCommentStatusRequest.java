package com.cinema.modules.community.dto.request;

import com.cinema.modules.community.enums.DiscussionCommentStatus;
import jakarta.validation.constraints.NotNull;

public record BlogCommentStatusRequest(@NotNull(message = "Vui lòng chọn trạng thái") DiscussionCommentStatus status) {
}
