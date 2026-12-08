package com.cinema.modules.ai.dto.response;

import java.util.List;

public record AiChatReplyResponse(
        String reply, List<KnowledgeSourceResponse> sources, List<AiChatCardResponse> cards, Long sessionId) {
}
