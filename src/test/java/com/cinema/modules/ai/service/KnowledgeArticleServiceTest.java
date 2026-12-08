package com.cinema.modules.ai.service;

import com.cinema.common.exception.AppException;
import com.cinema.config.properties.AiProperties;
import com.cinema.modules.ai.dto.request.KnowledgeArticleRequest;
import com.cinema.modules.ai.dto.response.AdminKnowledgeArticleResponse;
import com.cinema.modules.ai.entity.AiKnowledgeArticle;
import com.cinema.modules.ai.enums.KnowledgeCategory;
import com.cinema.modules.ai.enums.KnowledgeIndexState;
import com.cinema.modules.ai.repository.AiKnowledgeArticleRepository;
import com.cinema.modules.ai.service.interfaces.IKnowledgeEmbeddingService;
import com.cinema.modules.ai.service.interfaces.IKnowledgeRetrievalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeArticleServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T03:00:00Z");
    private static final Instant EARLIER = Instant.parse("2026-12-01T03:00:00Z");
    private static final String EMBEDDING_MODEL = "text-embedding-3-small";

    @Mock
    private AiKnowledgeArticleRepository aiKnowledgeArticleRepository;

    @Mock
    private IKnowledgeEmbeddingService knowledgeEmbeddingService;

    @Mock
    private IKnowledgeRetrievalService knowledgeRetrievalService;

    @Mock
    private AiModelProvider aiModelProvider;

    private KnowledgeArticleService knowledgeArticleService;

    @BeforeEach
    void setUp() {
        knowledgeArticleService = new KnowledgeArticleService(aiKnowledgeArticleRepository, knowledgeEmbeddingService,
                knowledgeRetrievalService, aiModelProvider,
                new AiProperties("CinemaSphere", EMBEDDING_MODEL, 1536, 4, 0.35, 10, 6, 80, 50, List.of()),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void rejectsATitleThatOnlyDiffersByCaseOrSpacingInTheSameCategory() {
        when(aiKnowledgeArticleRepository.findByCategory(KnowledgeCategory.FAQ))
                .thenReturn(List.of(article(1L, "Giờ mở cửa", 0)));

        AppException appException = assertThrows(AppException.class, () -> knowledgeArticleService.createArticle(
                new KnowledgeArticleRequest(KnowledgeCategory.FAQ, "  giờ MỞ   cửa ", "Nội dung", true, null)));

        assertEquals("KNOWLEDGE_TITLE_EXISTS", appException.getErrorCode());
        verify(aiKnowledgeArticleRepository, never()).saveAndFlush(any(AiKnowledgeArticle.class));
    }

    @Test
    void createsTrimmedArticleAndIndexesIt() {
        when(aiKnowledgeArticleRepository.findByCategory(KnowledgeCategory.FAQ)).thenReturn(List.of());
        when(aiKnowledgeArticleRepository.saveAndFlush(any(AiKnowledgeArticle.class))).thenAnswer(invocation -> {
            AiKnowledgeArticle aiKnowledgeArticle = invocation.getArgument(0);
            aiKnowledgeArticle.setId(5L);
            return aiKnowledgeArticle;
        });
        when(knowledgeEmbeddingService.indexArticle(any(AiKnowledgeArticle.class))).thenReturn(true);
        AiKnowledgeArticle indexedAiKnowledgeArticle = article(5L, "Giờ mở cửa", 0);
        indexedAiKnowledgeArticle.setEmbeddedAt(NOW);
        indexedAiKnowledgeArticle.setEmbeddingModel(EMBEDDING_MODEL);
        when(aiKnowledgeArticleRepository.findById(5L)).thenReturn(Optional.of(indexedAiKnowledgeArticle));

        AdminKnowledgeArticleResponse adminKnowledgeArticleResponse = knowledgeArticleService.createArticle(
                new KnowledgeArticleRequest(KnowledgeCategory.FAQ, "  Giờ mở cửa ", "  Nội dung  ", true, null));

        assertEquals(KnowledgeIndexState.INDEXED, adminKnowledgeArticleResponse.indexState());
        assertEquals("Giờ mở cửa", adminKnowledgeArticleResponse.title());
    }

    @Test
    void keepsTheArticleSavedButPendingWhenIndexingFails() {
        when(aiKnowledgeArticleRepository.findByCategory(KnowledgeCategory.FAQ)).thenReturn(List.of());
        when(aiKnowledgeArticleRepository.saveAndFlush(any(AiKnowledgeArticle.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(knowledgeEmbeddingService.indexArticle(any(AiKnowledgeArticle.class))).thenReturn(false);

        AdminKnowledgeArticleResponse adminKnowledgeArticleResponse = knowledgeArticleService.createArticle(
                new KnowledgeArticleRequest(KnowledgeCategory.FAQ, "Tiêu đề", "Nội dung", true, null));

        assertEquals(KnowledgeIndexState.PENDING, adminKnowledgeArticleResponse.indexState());
        assertEquals("Nội dung", adminKnowledgeArticleResponse.content());
        assertEquals(NOW, adminKnowledgeArticleResponse.createdAt());
    }

    @Test
    void rejectsUpdatesBasedOnAnOldVersion() {
        when(aiKnowledgeArticleRepository.findById(1L)).thenReturn(Optional.of(article(1L, "Giờ mở cửa", 3)));

        AppException appException = assertThrows(AppException.class, () -> knowledgeArticleService.updateArticle(1L,
                new KnowledgeArticleRequest(KnowledgeCategory.FAQ, "Giờ mở cửa", "Mới", true, 2L)));

        assertEquals(HttpStatus.CONFLICT, appException.getStatus());
        assertEquals("CONCURRENT_MODIFICATION", appException.getErrorCode());
    }

    @Test
    void contentChangesInvalidateTheVectorAndReindex() {
        AiKnowledgeArticle aiKnowledgeArticle = indexedArticle();
        when(aiKnowledgeArticleRepository.findById(1L)).thenReturn(Optional.of(aiKnowledgeArticle));
        when(aiKnowledgeArticleRepository.findByCategory(KnowledgeCategory.FAQ)).thenReturn(List.of(aiKnowledgeArticle));
        when(aiKnowledgeArticleRepository.saveAndFlush(aiKnowledgeArticle)).thenReturn(aiKnowledgeArticle);
        when(knowledgeEmbeddingService.indexArticle(aiKnowledgeArticle)).thenReturn(false);

        knowledgeArticleService.updateArticle(1L,
                new KnowledgeArticleRequest(KnowledgeCategory.FAQ, "Giờ mở cửa", "Nội dung mới", true, 0L));

        assertNull(aiKnowledgeArticle.getEmbeddedAt());
        assertNull(aiKnowledgeArticle.getEmbeddingModel());
        assertEquals(NOW, aiKnowledgeArticle.getUpdatedAt());
        verify(knowledgeEmbeddingService).indexArticle(aiKnowledgeArticle);
    }

    @Test
    void togglingActiveKeepsTheExistingVector() {
        AiKnowledgeArticle aiKnowledgeArticle = indexedArticle();
        when(aiKnowledgeArticleRepository.findById(1L)).thenReturn(Optional.of(aiKnowledgeArticle));
        when(aiKnowledgeArticleRepository.findByCategory(KnowledgeCategory.FAQ)).thenReturn(List.of(aiKnowledgeArticle));
        when(aiKnowledgeArticleRepository.saveAndFlush(aiKnowledgeArticle)).thenReturn(aiKnowledgeArticle);

        AdminKnowledgeArticleResponse adminKnowledgeArticleResponse = knowledgeArticleService.updateArticle(1L,
                new KnowledgeArticleRequest(KnowledgeCategory.FAQ, "Giờ mở cửa", "Nội dung", false, 0L));

        assertNotNull(aiKnowledgeArticle.getEmbeddedAt());
        assertEquals(KnowledgeIndexState.INDEXED, adminKnowledgeArticleResponse.indexState());
        verify(knowledgeEmbeddingService, never()).indexArticle(any(AiKnowledgeArticle.class));
    }

    @Test
    void reportsVectorsFromAnotherEmbeddingModelAsOutdated() {
        AiKnowledgeArticle aiKnowledgeArticle = indexedArticle();
        aiKnowledgeArticle.setEmbeddingModel("gemini-embedding-001");
        when(aiKnowledgeArticleRepository.findAllOrdered()).thenReturn(List.of(aiKnowledgeArticle));

        assertEquals(KnowledgeIndexState.OUTDATED, knowledgeArticleService.findArticles().getFirst().indexState());
    }

    @Test
    void previewSearchRequiresAQuery() {
        AppException appException = assertThrows(AppException.class, () -> knowledgeArticleService.previewSearch(" "));

        assertEquals("QUERY_REQUIRED", appException.getErrorCode());
    }

    private static AiKnowledgeArticle indexedArticle() {
        AiKnowledgeArticle aiKnowledgeArticle = article(1L, "Giờ mở cửa", 0);
        aiKnowledgeArticle.setEmbeddedAt(EARLIER);
        aiKnowledgeArticle.setEmbeddingModel(EMBEDDING_MODEL);
        return aiKnowledgeArticle;
    }

    private static AiKnowledgeArticle article(Long id, String title, long version) {
        AiKnowledgeArticle aiKnowledgeArticle = new AiKnowledgeArticle();
        aiKnowledgeArticle.setId(id);
        aiKnowledgeArticle.setCategory(KnowledgeCategory.FAQ);
        aiKnowledgeArticle.setTitle(title);
        aiKnowledgeArticle.setContent("Nội dung");
        aiKnowledgeArticle.setActive(true);
        aiKnowledgeArticle.setCreatedAt(EARLIER);
        aiKnowledgeArticle.setUpdatedAt(EARLIER);
        aiKnowledgeArticle.setVersion(version);
        return aiKnowledgeArticle;
    }
}
