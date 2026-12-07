package com.cinema.modules.ai.dto.response;

public record KnowledgeReindexResponse(int indexedCount, int failedCount, long remainingCount) {
}
