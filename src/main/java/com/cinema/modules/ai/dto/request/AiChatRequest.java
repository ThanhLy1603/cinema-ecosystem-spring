package com.cinema.modules.ai.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AiChatRequest(
        @NotBlank(message = "Vui lòng nhập câu hỏi") @Size(max = 1000, message = "Câu hỏi tối đa 1000 ký tự") String message,
        @Size(max = 40, message = "Lịch sử trò chuyện quá dài") List<@Valid AiChatHistoryMessageRequest> history,
        @Positive(message = "Cuộc trò chuyện không hợp lệ") Long sessionId) {
}
