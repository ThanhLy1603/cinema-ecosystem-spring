package com.cinema.modules.ai.service;

import com.cinema.common.exception.AppException;
import com.cinema.config.properties.AiProperties;
import com.cinema.modules.ai.dto.request.KnowledgeArticleRequest;
import com.cinema.modules.ai.dto.response.AdminAiStatusResponse;
import com.cinema.modules.ai.dto.response.AdminKnowledgeArticleResponse;
import com.cinema.modules.ai.dto.response.KnowledgeMatchResponse;
import com.cinema.modules.ai.dto.response.KnowledgeReindexResponse;
import com.cinema.modules.ai.entity.AiKnowledgeArticle;
import com.cinema.modules.ai.enums.KnowledgeCategory;
import com.cinema.modules.ai.enums.KnowledgeIndexState;
import com.cinema.modules.ai.repository.AiKnowledgeArticleRepository;
import com.cinema.modules.ai.service.interfaces.IKnowledgeArticleService;
import com.cinema.modules.ai.service.interfaces.IKnowledgeEmbeddingService;
import com.cinema.modules.ai.service.interfaces.IKnowledgeRetrievalService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class KnowledgeArticleService implements IKnowledgeArticleService {

    static final int PREVIEW_LIMIT = 5;
    static final int MAX_PREVIEW_QUERY_LENGTH = 1000;

    private final AiKnowledgeArticleRepository aiKnowledgeArticleRepository;
    private final IKnowledgeEmbeddingService knowledgeEmbeddingService;
    private final IKnowledgeRetrievalService knowledgeRetrievalService;
    private final AiModelProvider aiModelProvider;
    private final AiProperties aiProperties;
    private final Clock clock;

    @Override
    public List<AdminKnowledgeArticleResponse> findArticles() {
        return aiKnowledgeArticleRepository.findAllOrdered().stream().map(this::toResponse).toList();
    }

    @Override
    public AdminAiStatusResponse getStatus() {
        return new AdminAiStatusResponse(aiModelProvider.isChatAvailable(), aiModelProvider.isEmbeddingAvailable(),
                aiProperties.embeddingModelLabel(), aiKnowledgeArticleRepository.count(),
                knowledgeEmbeddingService.countPendingArticles());
    }

    @Override
    public AdminKnowledgeArticleResponse createArticle(KnowledgeArticleRequest knowledgeArticleRequest) {
        String title = knowledgeArticleRequest.title().strip();
        assertTitleAvailable(knowledgeArticleRequest.category(), title, null);
        Instant now = clock.instant();
        AiKnowledgeArticle aiKnowledgeArticle = new AiKnowledgeArticle();
        aiKnowledgeArticle.setCategory(knowledgeArticleRequest.category());
        aiKnowledgeArticle.setTitle(title);
        aiKnowledgeArticle.setContent(knowledgeArticleRequest.content().strip());
        aiKnowledgeArticle.setActive(knowledgeArticleRequest.active());
        aiKnowledgeArticle.setCreatedAt(now);
        aiKnowledgeArticle.setUpdatedAt(now);
        return saveAndIndex(aiKnowledgeArticle);
    }

    @Override
    public AdminKnowledgeArticleResponse updateArticle(Long articleId, KnowledgeArticleRequest knowledgeArticleRequest) {
        if (knowledgeArticleRequest.version() == null) {
            throw new AppException("Thiếu phiên bản của bài tri thức", HttpStatus.BAD_REQUEST, "VERSION_REQUIRED");
        }
        AiKnowledgeArticle aiKnowledgeArticle = requireArticle(articleId);
        if (aiKnowledgeArticle.getVersion() != knowledgeArticleRequest.version()) {
            throw new AppException("Bài tri thức vừa được người khác cập nhật, hãy tải lại trang để lấy bản mới nhất",
                    HttpStatus.CONFLICT, "CONCURRENT_MODIFICATION");
        }
        String title = knowledgeArticleRequest.title().strip();
        String content = knowledgeArticleRequest.content().strip();
        assertTitleAvailable(knowledgeArticleRequest.category(), title, articleId);
        boolean contentChanged = aiKnowledgeArticle.getCategory() != knowledgeArticleRequest.category()
                || !Objects.equals(aiKnowledgeArticle.getTitle(), title)
                || !Objects.equals(aiKnowledgeArticle.getContent(), content);
        aiKnowledgeArticle.setCategory(knowledgeArticleRequest.category());
        aiKnowledgeArticle.setTitle(title);
        aiKnowledgeArticle.setContent(content);
        aiKnowledgeArticle.setActive(knowledgeArticleRequest.active());
        aiKnowledgeArticle.setUpdatedAt(clock.instant());
        if (contentChanged) {
            aiKnowledgeArticle.setEmbeddedAt(null);
            aiKnowledgeArticle.setEmbeddingModel(null);
        }
        return saveAndIndex(aiKnowledgeArticle);
    }

    @Override
    public void deleteArticle(Long articleId) {
        aiKnowledgeArticleRepository.delete(requireArticle(articleId));
    }

    @Override
    public KnowledgeReindexResponse reindexPendingArticles() {
        return knowledgeEmbeddingService.indexPendingArticles();
    }

    @Override
    public List<KnowledgeMatchResponse> previewSearch(String query) {
        if (query == null || query.isBlank()) {
            throw new AppException("Vui lòng nhập câu hỏi để thử tìm", HttpStatus.BAD_REQUEST, "QUERY_REQUIRED");
        }
        if (query.length() > MAX_PREVIEW_QUERY_LENGTH) {
            throw new AppException("Câu hỏi tối đa 1000 ký tự", HttpStatus.BAD_REQUEST, "QUERY_TOO_LONG");
        }
        return knowledgeRetrievalService.findRelevant(query, PREVIEW_LIMIT, 0);
    }

    private AdminKnowledgeArticleResponse saveAndIndex(AiKnowledgeArticle aiKnowledgeArticle) {
        AiKnowledgeArticle savedAiKnowledgeArticle;
        try {
            savedAiKnowledgeArticle = aiKnowledgeArticleRepository.saveAndFlush(aiKnowledgeArticle);
        } catch (DataIntegrityViolationException dataIntegrityViolationException) {
            throw titleTaken();
        }
        if (savedAiKnowledgeArticle.getEmbeddedAt() == null
                && knowledgeEmbeddingService.indexArticle(savedAiKnowledgeArticle)) {
            return toResponse(requireArticle(savedAiKnowledgeArticle.getId()));
        }
        return toResponse(savedAiKnowledgeArticle);
    }

    private void assertTitleAvailable(KnowledgeCategory knowledgeCategory, String title, Long excludedId) {
        String normalizedTitle = normalizeTitle(title);
        boolean titleTaken = aiKnowledgeArticleRepository.findByCategory(knowledgeCategory).stream()
                .anyMatch(aiKnowledgeArticle -> !aiKnowledgeArticle.getId().equals(excludedId)
                        && normalizeTitle(aiKnowledgeArticle.getTitle()).equals(normalizedTitle));
        if (titleTaken) {
            throw titleTaken();
        }
    }

    private AiKnowledgeArticle requireArticle(Long articleId) {
        return aiKnowledgeArticleRepository.findById(articleId)
                .orElseThrow(() -> new AppException("Không tìm thấy bài tri thức", HttpStatus.NOT_FOUND,
                        "KNOWLEDGE_NOT_FOUND"));
    }

    private AdminKnowledgeArticleResponse toResponse(AiKnowledgeArticle aiKnowledgeArticle) {
        return new AdminKnowledgeArticleResponse(aiKnowledgeArticle.getId(), aiKnowledgeArticle.getCategory(),
                aiKnowledgeArticle.getTitle(), aiKnowledgeArticle.getContent(), aiKnowledgeArticle.isActive(),
                indexStateOf(aiKnowledgeArticle), aiKnowledgeArticle.getEmbeddedAt(),
                aiKnowledgeArticle.getCreatedAt(), aiKnowledgeArticle.getUpdatedAt(), aiKnowledgeArticle.getVersion());
    }

    private KnowledgeIndexState indexStateOf(AiKnowledgeArticle aiKnowledgeArticle) {
        if (aiKnowledgeArticle.getEmbeddedAt() == null) {
            return KnowledgeIndexState.PENDING;
        }
        return aiProperties.embeddingModelLabel().equals(aiKnowledgeArticle.getEmbeddingModel())
                ? KnowledgeIndexState.INDEXED
                : KnowledgeIndexState.OUTDATED;
    }

    static String normalizeTitle(String title) {
        return Normalizer.normalize(title, Normalizer.Form.NFC).strip().replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    private static AppException titleTaken() {
        return new AppException("Nhóm này đã có bài tri thức cùng tiêu đề", HttpStatus.CONFLICT,
                "KNOWLEDGE_TITLE_EXISTS");
    }
}
