package com.cinema.modules.ai.service;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class AiModelProvider {

    private final ObjectProvider<ChatModel> chatModelProvider;
    private final ObjectProvider<EmbeddingModel> embeddingModelProvider;

    public Optional<ChatModel> chatModel() {
        return Optional.ofNullable(chatModelProvider.getIfAvailable());
    }

    public Optional<EmbeddingModel> embeddingModel() {
        return Optional.ofNullable(embeddingModelProvider.getIfAvailable());
    }

    public boolean isChatAvailable() {
        return chatModel().isPresent();
    }

    public boolean isEmbeddingAvailable() {
        return embeddingModel().isPresent();
    }
}
