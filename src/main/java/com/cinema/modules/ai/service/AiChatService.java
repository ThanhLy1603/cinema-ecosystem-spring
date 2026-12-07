package com.cinema.modules.ai.service;

import com.cinema.common.exception.AppException;
import com.cinema.common.ratelimit.RateLimiter;
import com.cinema.config.properties.AiProperties;
import com.cinema.modules.ai.dto.request.AiChatHistoryMessageRequest;
import com.cinema.modules.ai.dto.request.AiChatRequest;
import com.cinema.modules.ai.dto.response.AiChatReplyResponse;
import com.cinema.modules.ai.dto.response.AiStatusResponse;
import com.cinema.modules.ai.dto.response.KnowledgeMatchResponse;
import com.cinema.modules.ai.dto.response.KnowledgeSourceResponse;
import com.cinema.modules.ai.enums.AiChatRole;
import com.cinema.modules.ai.service.interfaces.IAiChatService;
import com.cinema.modules.ai.service.interfaces.IKnowledgeRetrievalService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiChatService implements IAiChatService {

    static final String AI_UNAVAILABLE = "AI_UNAVAILABLE";
    static final String AI_RATE_LIMITED = "AI_RATE_LIMITED";
    static final String FALLBACK_REPLY = "Xin lỗi, mình chưa trả lời được câu này. Bạn thử hỏi lại theo cách khác nhé.";
    private static final Duration MINUTE_WINDOW = Duration.ofMinutes(1);
    private static final Duration DAY_WINDOW = Duration.ofDays(1);

    private final AiModelProvider aiModelProvider;
    private final IKnowledgeRetrievalService knowledgeRetrievalService;
    private final AiPromptBuilder aiPromptBuilder;
    private final RateLimiter rateLimiter;
    private final AiProperties aiProperties;

    @Override
    public AiStatusResponse getStatus() {
        return new AiStatusResponse(aiModelProvider.isChatAvailable(), aiProperties.assistantName());
    }

    @Override
    public AiChatReplyResponse chat(String clientKey, AiChatRequest aiChatRequest) {
        ChatModel chatModel = aiModelProvider.chatModel().orElseThrow(() -> new AppException(
                "Trợ lý AI chưa được bật", HttpStatus.SERVICE_UNAVAILABLE, AI_UNAVAILABLE));
        assertWithinRateLimit(clientKey);
        String message = aiChatRequest.message().strip();
        List<AiChatHistoryMessageRequest> recentHistory = recentHistory(aiChatRequest.history());
        List<KnowledgeMatchResponse> knowledgeMatchResponses = retrieveKnowledge(retrievalQuery(recentHistory, message));

        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(aiPromptBuilder.buildSystemPrompt(knowledgeMatchResponses)));
        recentHistory.forEach(aiChatHistoryMessageRequest -> messages.add(toMessage(aiChatHistoryMessageRequest)));
        messages.add(new UserMessage(message));

        String reply = callModel(chatModel, new Prompt(messages));
        List<KnowledgeSourceResponse> knowledgeSourceResponses = knowledgeMatchResponses.stream()
                .map(knowledgeMatchResponse -> new KnowledgeSourceResponse(knowledgeMatchResponse.id(),
                        knowledgeMatchResponse.category(), knowledgeMatchResponse.title()))
                .toList();
        return new AiChatReplyResponse(reply, knowledgeSourceResponses);
    }

    private void assertWithinRateLimit(String clientKey) {
        boolean allowed = rateLimiter.tryAcquire("ai-chat:minute:" + clientKey,
                Math.max(1, aiProperties.chatMessagesPerMinute()), MINUTE_WINDOW)
                && rateLimiter.tryAcquire("ai-chat:day:" + clientKey,
                Math.max(1, aiProperties.chatMessagesPerDay()), DAY_WINDOW);
        if (!allowed) {
            throw new AppException("Bạn hỏi hơi nhanh, vui lòng chờ một chút rồi thử lại", HttpStatus.TOO_MANY_REQUESTS,
                    AI_RATE_LIMITED);
        }
    }

    private List<AiChatHistoryMessageRequest> recentHistory(List<AiChatHistoryMessageRequest> history) {
        if (history == null || history.isEmpty()) {
            return List.of();
        }
        int maxHistoryMessages = Math.max(0, aiProperties.maxHistoryMessages());
        List<AiChatHistoryMessageRequest> recentHistory = history.subList(
                Math.max(0, history.size() - maxHistoryMessages), history.size());
        int firstUserIndex = 0;
        while (firstUserIndex < recentHistory.size()
                && recentHistory.get(firstUserIndex).role() != AiChatRole.USER) {
            firstUserIndex++;
        }
        return List.copyOf(recentHistory.subList(firstUserIndex, recentHistory.size()));
    }

    static String retrievalQuery(List<AiChatHistoryMessageRequest> recentHistory, String message) {
        for (int i = recentHistory.size() - 1; i >= 0; i--) {
            AiChatHistoryMessageRequest aiChatHistoryMessageRequest = recentHistory.get(i);
            if (aiChatHistoryMessageRequest.role() == AiChatRole.USER) {
                return aiChatHistoryMessageRequest.content().strip() + "\n" + message;
            }
        }
        return message;
    }

    private List<KnowledgeMatchResponse> retrieveKnowledge(String query) {
        if (!aiModelProvider.isEmbeddingAvailable()) {
            return List.of();
        }
        try {
            return knowledgeRetrievalService.findRelevant(query, aiProperties.retrievalTopK(),
                    aiProperties.minSimilarity());
        } catch (RuntimeException runtimeException) {
            log.warn("Không tra được cơ sở tri thức cho trợ lý AI, trả lời không có tài liệu", runtimeException);
            return List.of();
        }
    }

    private static Message toMessage(AiChatHistoryMessageRequest aiChatHistoryMessageRequest) {
        String content = aiChatHistoryMessageRequest.content().strip();
        return aiChatHistoryMessageRequest.role() == AiChatRole.ASSISTANT
                ? new AssistantMessage(content)
                : new UserMessage(content);
    }

    private static String callModel(ChatModel chatModel, Prompt prompt) {
        ChatResponse chatResponse;
        try {
            chatResponse = chatModel.call(prompt);
        } catch (RuntimeException runtimeException) {
            log.warn("Gọi model chat của trợ lý AI thất bại", runtimeException);
            throw new AppException("Trợ lý đang bận, vui lòng thử lại sau ít phút", HttpStatus.SERVICE_UNAVAILABLE,
                    AI_UNAVAILABLE);
        }
        Generation generation = chatResponse == null ? null : chatResponse.getResult();
        String reply = generation == null || generation.getOutput() == null ? null : generation.getOutput().getText();
        return reply == null || reply.isBlank() ? FALLBACK_REPLY : reply.strip();
    }
}
