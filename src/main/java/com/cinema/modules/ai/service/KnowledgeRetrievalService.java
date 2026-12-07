package com.cinema.modules.ai.service;

import com.cinema.config.properties.AiProperties;
import com.cinema.modules.ai.dto.response.KnowledgeMatchResponse;
import com.cinema.modules.ai.enums.KnowledgeCategory;
import com.cinema.modules.ai.repository.AiKnowledgeArticleRepository;
import com.cinema.modules.ai.repository.projection.KnowledgeMatchRow;
import com.cinema.modules.ai.service.interfaces.IKnowledgeEmbeddingService;
import com.cinema.modules.ai.service.interfaces.IKnowledgeRetrievalService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class KnowledgeRetrievalService implements IKnowledgeRetrievalService {

    private static final int MAX_LIMIT = 10;

    private final AiKnowledgeArticleRepository aiKnowledgeArticleRepository;
    private final IKnowledgeEmbeddingService knowledgeEmbeddingService;
    private final AiProperties aiProperties;

    @Override
    public List<KnowledgeMatchResponse> findRelevant(String query, int limit, double minSimilarity) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        String queryEmbedding = knowledgeEmbeddingService.embedAsVectorText(query.strip());
        int boundedLimit = Math.clamp(limit, 1, MAX_LIMIT);
        return aiKnowledgeArticleRepository
                .findNearest(queryEmbedding, aiProperties.embeddingModelLabel(), boundedLimit)
                .stream()
                .filter(knowledgeMatchRow -> similarityOf(knowledgeMatchRow) >= minSimilarity)
                .map(KnowledgeRetrievalService::toResponse)
                .toList();
    }

    private static double similarityOf(KnowledgeMatchRow knowledgeMatchRow) {
        return knowledgeMatchRow.getSimilarity() == null ? 0 : knowledgeMatchRow.getSimilarity();
    }

    private static KnowledgeMatchResponse toResponse(KnowledgeMatchRow knowledgeMatchRow) {
        return new KnowledgeMatchResponse(knowledgeMatchRow.getId(),
                KnowledgeCategory.valueOf(knowledgeMatchRow.getCategory()), knowledgeMatchRow.getTitle(),
                knowledgeMatchRow.getContent(), similarityOf(knowledgeMatchRow));
    }
}
