package com.cinema.modules.ai.dto.response;

import com.cinema.modules.ai.enums.AiChatRole;

import java.time.Instant;
import java.util.List;

public record AiChatMessageResponse(
        Long id,
        AiChatRole role,
        String content,
        List<KnowledgeSourceResponse> sources,
        List<AiChatCardResponse> cards,
        Instant createdAt) {
}
