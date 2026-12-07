package com.cinema.modules.ai.service;

import com.cinema.modules.ai.dto.response.KnowledgeReindexResponse;
import com.cinema.modules.ai.service.interfaces.IKnowledgeEmbeddingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class KnowledgeIndexStartupRunner {

    private final IKnowledgeEmbeddingService knowledgeEmbeddingService;
    private final AiModelProvider aiModelProvider;

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void indexPendingArticlesOnStartup() {
        if (!aiModelProvider.isEmbeddingAvailable()) {
            log.info("Trợ lý AI: chưa cấu hình model embedding, bỏ qua tạo vector cho cơ sở tri thức");
            return;
        }
        try {
            KnowledgeReindexResponse knowledgeReindexResponse = knowledgeEmbeddingService.indexPendingArticles();
            log.info("Trợ lý AI: đã tạo vector cho {} bài, lỗi {} bài, còn chờ {} bài",
                    knowledgeReindexResponse.indexedCount(), knowledgeReindexResponse.failedCount(),
                    knowledgeReindexResponse.remainingCount());
        } catch (RuntimeException runtimeException) {
            log.warn("Trợ lý AI: không tạo được vector cho cơ sở tri thức lúc khởi động", runtimeException);
        }
    }
}
