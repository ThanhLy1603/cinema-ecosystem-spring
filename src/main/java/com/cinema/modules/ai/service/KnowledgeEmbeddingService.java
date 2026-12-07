package com.cinema.modules.ai.service;

import com.cinema.common.exception.AppException;
import com.cinema.config.properties.AiProperties;
import com.cinema.modules.ai.dto.response.KnowledgeReindexResponse;
import com.cinema.modules.ai.entity.AiKnowledgeArticle;
import com.cinema.modules.ai.repository.AiKnowledgeArticleRepository;
import com.cinema.modules.ai.service.interfaces.IKnowledgeEmbeddingService;
import com.cinema.modules.ai.util.PgVectorText;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeEmbeddingService implements IKnowledgeEmbeddingService {

    static final String EMBEDDING_UNAVAILABLE = "AI_EMBEDDING_UNAVAILABLE";

    private final AiKnowledgeArticleRepository aiKnowledgeArticleRepository;
    private final AiModelProvider aiModelProvider;
    private final AiProperties aiProperties;
    private final Clock clock;

    @Override
    public String embedAsVectorText(String text) {
        EmbeddingModel embeddingModel = aiModelProvider.embeddingModel()
                .orElseThrow(KnowledgeEmbeddingService::embeddingUnavailable);
        float[] embedding = embeddingModel.embed(text);
        if (embedding.length != aiProperties.embeddingDimensions()) {
            throw new IllegalStateException("Model embedding trả về " + embedding.length + " chiều, cột embedding cần "
                    + aiProperties.embeddingDimensions() + " chiều");
        }
        return PgVectorText.format(embedding);
    }

    @Override
    public boolean indexArticle(AiKnowledgeArticle aiKnowledgeArticle) {
        if (!aiModelProvider.isEmbeddingAvailable()) {
            return false;
        }
        try {
            String embedding = embedAsVectorText(textToEmbed(aiKnowledgeArticle));
            return aiKnowledgeArticleRepository.storeEmbedding(aiKnowledgeArticle.getId(),
                    aiKnowledgeArticle.getVersion(), embedding, clock.instant(),
                    aiProperties.embeddingModelLabel()) == 1;
        } catch (RuntimeException runtimeException) {
            log.warn("Không tạo được vector cho bài tri thức {}", aiKnowledgeArticle.getId(), runtimeException);
            return false;
        }
    }

    @Override
    public KnowledgeReindexResponse indexPendingArticles() {
        if (!aiModelProvider.isEmbeddingAvailable()) {
            throw embeddingUnavailable();
        }
        List<Long> articleIds = aiKnowledgeArticleRepository.findIdsNeedingEmbedding(
                aiProperties.embeddingModelLabel(), Math.max(1, aiProperties.reindexBatchSize()));
        int indexedCount = 0;
        int failedCount = 0;
        for (Long articleId : articleIds) {
            boolean indexed = aiKnowledgeArticleRepository.findById(articleId)
                    .map(this::indexArticle)
                    .orElse(false);
            if (indexed) {
                indexedCount++;
            } else {
                failedCount++;
            }
        }
        return new KnowledgeReindexResponse(indexedCount, failedCount, countPendingArticles());
    }

    @Override
    public long countPendingArticles() {
        return aiKnowledgeArticleRepository.countNeedingEmbedding(aiProperties.embeddingModelLabel());
    }

    static String textToEmbed(AiKnowledgeArticle aiKnowledgeArticle) {
        return aiKnowledgeArticle.getCategory().getLabel() + ": " + aiKnowledgeArticle.getTitle().strip()
                + "\n" + aiKnowledgeArticle.getContent().strip();
    }

    private static AppException embeddingUnavailable() {
        return new AppException("Chưa cấu hình model tạo vector cho trợ lý AI", HttpStatus.SERVICE_UNAVAILABLE,
                EMBEDDING_UNAVAILABLE);
    }
}
