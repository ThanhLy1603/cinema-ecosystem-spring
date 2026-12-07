package com.cinema.modules.ai.dto.response;

import com.cinema.modules.ai.enums.KnowledgeCategory;
import com.cinema.modules.ai.enums.KnowledgeIndexState;

import java.time.Instant;

public record AdminKnowledgeArticleResponse(
        Long id,
        KnowledgeCategory category,
        String title,
        String content,
        boolean active,
        KnowledgeIndexState indexState,
        Instant embeddedAt,
        Instant createdAt,
        Instant updatedAt,
        long version) {
}
