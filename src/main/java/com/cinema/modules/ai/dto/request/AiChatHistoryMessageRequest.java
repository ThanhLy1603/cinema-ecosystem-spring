package com.cinema.modules.ai.dto.request;

import com.cinema.modules.ai.enums.AiChatRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AiChatHistoryMessageRequest(
        @NotNull(message = "Thiếu vai trò của tin nhắn") AiChatRole role,
        @NotBlank(message = "Tin nhắn trống") @Size(max = 4000, message = "Tin nhắn trước đó quá dài") String content) {
}
