package com.cinema.modules.ai.dto.response;

import com.cinema.modules.ai.enums.KnowledgeCategory;

public record KnowledgeSourceResponse(Long id, KnowledgeCategory category, String title) {
}
