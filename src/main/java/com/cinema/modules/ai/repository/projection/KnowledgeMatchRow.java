package com.cinema.modules.ai.repository.projection;

public interface KnowledgeMatchRow {

    Long getId();

    String getCategory();

    String getTitle();

    String getContent();

    Double getSimilarity();
}
