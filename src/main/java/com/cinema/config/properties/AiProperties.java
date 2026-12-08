package com.cinema.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(
        @DefaultValue("CinemaSphere") String assistantName,
        @DefaultValue("") String embeddingModel,
        @DefaultValue("1536") int embeddingDimensions,
        @DefaultValue("4") int retrievalTopK,
        @DefaultValue("0.35") double minSimilarity,
        @DefaultValue("10") int maxHistoryMessages,
        @DefaultValue("6") int chatMessagesPerMinute,
        @DefaultValue("80") int chatMessagesPerDay,
        @DefaultValue("50") int reindexBatchSize,
        @DefaultValue List<String> fallbackChatModels) {

    public List<String> fallbackChatModelNames() {
        return fallbackChatModels == null ? List.of() : fallbackChatModels.stream()
                .filter(fallbackChatModel -> fallbackChatModel != null && !fallbackChatModel.isBlank())
                .map(String::strip)
                .distinct()
                .toList();
    }

    public String embeddingModelLabel() {
        return embeddingModel.isBlank() ? "default" : embeddingModel.strip();
    }
}
