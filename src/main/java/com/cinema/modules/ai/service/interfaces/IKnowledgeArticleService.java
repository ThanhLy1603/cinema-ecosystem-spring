package com.cinema.modules.ai.service.interfaces;

import com.cinema.modules.ai.dto.request.KnowledgeArticleRequest;
import com.cinema.modules.ai.dto.response.AdminAiStatusResponse;
import com.cinema.modules.ai.dto.response.AdminKnowledgeArticleResponse;
import com.cinema.modules.ai.dto.response.KnowledgeMatchResponse;
import com.cinema.modules.ai.dto.response.KnowledgeReindexResponse;

import java.util.List;

public interface IKnowledgeArticleService {

    List<AdminKnowledgeArticleResponse> findArticles();

    AdminAiStatusResponse getStatus();

    AdminKnowledgeArticleResponse createArticle(KnowledgeArticleRequest knowledgeArticleRequest);

    AdminKnowledgeArticleResponse updateArticle(Long articleId, KnowledgeArticleRequest knowledgeArticleRequest);

    void deleteArticle(Long articleId);

    KnowledgeReindexResponse reindexPendingArticles();

    List<KnowledgeMatchResponse> previewSearch(String query);
}
