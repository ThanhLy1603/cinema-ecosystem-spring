package com.cinema.modules.ai.service.interfaces;

import com.cinema.modules.ai.dto.response.KnowledgeReindexResponse;
import com.cinema.modules.ai.entity.AiKnowledgeArticle;

public interface IKnowledgeEmbeddingService {

    String embedAsVectorText(String text);

    boolean indexArticle(AiKnowledgeArticle aiKnowledgeArticle);

    KnowledgeReindexResponse indexPendingArticles();

    long countPendingArticles();
}
