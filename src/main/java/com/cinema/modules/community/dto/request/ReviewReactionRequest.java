package com.cinema.modules.community.dto.request;

import com.cinema.modules.community.enums.ReviewReactionType;
import jakarta.validation.constraints.NotNull;

public record ReviewReactionRequest(
        @NotNull(message = "Vui lòng chọn loại tương tác") ReviewReactionType reactionType) {
}
