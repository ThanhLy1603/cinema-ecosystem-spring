package com.cinema.modules.ai.service;

import com.cinema.common.exception.AppException;
import com.cinema.config.properties.AiProperties;
import com.cinema.modules.ai.dto.response.KnowledgeReindexResponse;
import com.cinema.modules.ai.entity.AiKnowledgeArticle;
import com.cinema.modules.ai.enums.KnowledgeCategory;
import com.cinema.modules.ai.repository.AiKnowledgeArticleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.embedding.EmbeddingModel;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeEmbeddingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T03:00:00Z");

    @Mock
    private AiKnowledgeArticleRepository aiKnowledgeArticleRepository;

    @Mock
    private AiModelProvider aiModelProvider;

    @Mock
    private EmbeddingModel embeddingModel;

    private KnowledgeEmbeddingService knowledgeEmbeddingService;

    @BeforeEach
    void setUp() {
        knowledgeEmbeddingService = new KnowledgeEmbeddingService(aiKnowledgeArticleRepository, aiModelProvider,
                new AiProperties("CinemaSphere", "test-model", 3, 4, 0.35, 10, 6, 80, 2, List.of()),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void storesTheVectorGuardedByTheArticleVersion() {
        when(aiModelProvider.isEmbeddingAvailable()).thenReturn(true);
        when(aiModelProvider.embeddingModel()).thenReturn(Optional.of(embeddingModel));
        when(embeddingModel.embed("Câu hỏi thường gặp: Tiêu đề\nNội dung")).thenReturn(new float[]{0.1f, 0.2f, 0.3f});
        when(aiKnowledgeArticleRepository.storeEmbedding(7L, 4L, "[0.1,0.2,0.3]", NOW, "test-model")).thenReturn(1);

        assertTrue(knowledgeEmbeddingService.indexArticle(article(7L, 4L)));
    }

    @Test
    void doesNotStoreVectorsWithTheWrongDimension() {
        when(aiModelProvider.isEmbeddingAvailable()).thenReturn(true);
        when(aiModelProvider.embeddingModel()).thenReturn(Optional.of(embeddingModel));
        when(embeddingModel.embed(anyString())).thenReturn(new float[]{0.1f, 0.2f});

        assertFalse(knowledgeEmbeddingService.indexArticle(article(7L, 0L)));
        verify(aiKnowledgeArticleRepository, never())
                .storeEmbedding(anyLong(), anyLong(), anyString(), any(Instant.class), anyString());
    }

    @Test
    void indexesOnlyOneBatchAndReportsWhatRemains() {
        when(aiModelProvider.isEmbeddingAvailable()).thenReturn(true);
        when(aiModelProvider.embeddingModel()).thenReturn(Optional.of(embeddingModel));
        when(aiKnowledgeArticleRepository.findIdsNeedingEmbedding("test-model", 2)).thenReturn(List.of(1L, 2L));
        when(aiKnowledgeArticleRepository.findById(1L)).thenReturn(Optional.of(article(1L, 0L)));
        when(aiKnowledgeArticleRepository.findById(2L)).thenReturn(Optional.empty());
        when(embeddingModel.embed(anyString())).thenReturn(new float[]{1f, 0f, 0f});
        when(aiKnowledgeArticleRepository.storeEmbedding(eq(1L), eq(0L), anyString(), eq(NOW), eq("test-model")))
                .thenReturn(1);
        when(aiKnowledgeArticleRepository.countNeedingEmbedding("test-model")).thenReturn(5L);

        KnowledgeReindexResponse knowledgeReindexResponse = knowledgeEmbeddingService.indexPendingArticles();

        assertEquals(new KnowledgeReindexResponse(1, 1, 5L), knowledgeReindexResponse);
    }

    @Test
    void reindexRequiresAnEmbeddingModel() {
        when(aiModelProvider.isEmbeddingAvailable()).thenReturn(false);

        AppException appException = assertThrows(AppException.class,
                () -> knowledgeEmbeddingService.indexPendingArticles());

        assertEquals("AI_EMBEDDING_UNAVAILABLE", appException.getErrorCode());
        verify(aiKnowledgeArticleRepository, never()).findIdsNeedingEmbedding(anyString(), anyInt());
    }

    private static AiKnowledgeArticle article(Long id, long version) {
        AiKnowledgeArticle aiKnowledgeArticle = new AiKnowledgeArticle();
        aiKnowledgeArticle.setId(id);
        aiKnowledgeArticle.setVersion(version);
        aiKnowledgeArticle.setCategory(KnowledgeCategory.FAQ);
        aiKnowledgeArticle.setTitle(" Tiêu đề ");
        aiKnowledgeArticle.setContent("Nội dung ");
        return aiKnowledgeArticle;
    }
}
