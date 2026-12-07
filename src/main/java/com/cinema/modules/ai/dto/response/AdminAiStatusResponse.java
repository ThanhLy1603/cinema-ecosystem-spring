package com.cinema.modules.ai.dto.response;

public record AdminAiStatusResponse(
        boolean chatAvailable,
        boolean embeddingAvailable,
        String embeddingModel,
        long totalArticles,
        long pendingArticles) {
}
