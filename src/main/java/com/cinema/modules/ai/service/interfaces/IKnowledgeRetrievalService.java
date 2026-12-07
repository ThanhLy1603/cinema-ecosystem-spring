package com.cinema.modules.ai.service.interfaces;

import com.cinema.modules.ai.dto.response.KnowledgeMatchResponse;

import java.util.List;

public interface IKnowledgeRetrievalService {

    List<KnowledgeMatchResponse> findRelevant(String query, int limit, double minSimilarity);
}
