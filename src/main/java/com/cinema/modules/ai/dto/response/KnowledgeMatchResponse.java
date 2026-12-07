package com.cinema.modules.ai.dto.response;

import com.cinema.modules.ai.enums.KnowledgeCategory;

public record KnowledgeMatchResponse(Long id, KnowledgeCategory category, String title, String content, double similarity) {
}
