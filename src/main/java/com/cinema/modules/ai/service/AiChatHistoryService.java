package com.cinema.modules.ai.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.ai.dto.request.AiChatHistoryMessageRequest;
import com.cinema.modules.ai.dto.response.AiChatCardResponse;
import com.cinema.modules.ai.dto.response.AiChatMessageResponse;
import com.cinema.modules.ai.dto.response.AiChatReplyResponse;
import com.cinema.modules.ai.dto.response.AiChatSessionResponse;
import com.cinema.modules.ai.dto.response.KnowledgeSourceResponse;
import com.cinema.modules.ai.entity.AiChatMessage;
import com.cinema.modules.ai.entity.AiChatSession;
import com.cinema.modules.ai.enums.AiChatRole;
import com.cinema.modules.ai.repository.AiChatMessageRepository;
import com.cinema.modules.ai.repository.AiChatSessionRepository;
import com.cinema.modules.ai.service.interfaces.IAiChatHistoryService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiChatHistoryService implements IAiChatHistoryService {

    static final String SESSION_NOT_FOUND = "AI_CHAT_SESSION_NOT_FOUND";
    static final int MAX_SESSIONS_PER_USER = 30;
    static final int MAX_LOADED_MESSAGES = 200;
    static final int MAX_TITLE_LENGTH = 120;
    private static final String EMPTY_JSON_ARRAY = "[]";
    private static final TypeReference<List<KnowledgeSourceResponse>> SOURCES_TYPE = new TypeReference<>() { };
    private static final TypeReference<List<AiChatCardResponse>> CARDS_TYPE = new TypeReference<>() { };

    private final AiChatSessionRepository aiChatSessionRepository;
    private final AiChatMessageRepository aiChatMessageRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Transactional(readOnly = true)
    @Override
    public List<AiChatSessionResponse> listSessions(Long userId) {
        return aiChatSessionRepository.findRecentByUserId(userId, PageRequest.of(0, MAX_SESSIONS_PER_USER)).stream()
                .map(aiChatSession -> new AiChatSessionResponse(aiChatSession.getId(), aiChatSession.getTitle(),
                        aiChatSession.getCreatedAt(), aiChatSession.getUpdatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    @Override
    public List<AiChatMessageResponse> getMessages(Long userId, Long sessionId) {
        requireOwnedSession(userId, sessionId);
        return chronological(findLatestMessages(sessionId, MAX_LOADED_MESSAGES)).stream()
                .map(this::toMessageResponse)
                .toList();
    }

    @Transactional
    @Override
    public void deleteSession(Long userId, Long sessionId) {
        aiChatSessionRepository.delete(requireOwnedSession(userId, sessionId));
    }

    @Transactional(readOnly = true)
    @Override
    public List<AiChatHistoryMessageRequest> loadRecentHistory(Long userId, Long sessionId, int maxMessages) {
        requireOwnedSession(userId, sessionId);
        if (maxMessages <= 0) {
            return List.of();
        }
        return chronological(findLatestMessages(sessionId, maxMessages)).stream()
                .map(aiChatMessage -> new AiChatHistoryMessageRequest(aiChatMessage.getRole(), aiChatMessage.getContent()))
                .toList();
    }

    @Transactional
    @Override
    public Long saveExchange(Long userId, Long sessionId, String userMessage, AiChatReplyResponse aiChatReplyResponse) {
        Instant now = Instant.now(clock);
        AiChatSession aiChatSession = sessionId == null
                ? createSession(userId, userMessage, now)
                : requireOwnedSession(userId, sessionId);
        aiChatSession.setUpdatedAt(now);
        aiChatSessionRepository.save(aiChatSession);
        aiChatMessageRepository.save(newMessage(aiChatSession.getId(), AiChatRole.USER, userMessage, EMPTY_JSON_ARRAY,
                EMPTY_JSON_ARRAY, now));
        aiChatMessageRepository.save(newMessage(aiChatSession.getId(), AiChatRole.ASSISTANT,
                aiChatReplyResponse.reply(), toJson(aiChatReplyResponse.sources(), SOURCES_TYPE),
                toJson(aiChatReplyResponse.cards(), CARDS_TYPE),
                now));
        if (sessionId == null) {
            pruneOldSessions(userId);
        }
        return aiChatSession.getId();
    }

    private AiChatSession requireOwnedSession(Long userId, Long sessionId) {
        return aiChatSessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new AppException("Không tìm thấy cuộc trò chuyện", HttpStatus.NOT_FOUND,
                        SESSION_NOT_FOUND));
    }

    private AiChatSession createSession(Long userId, String userMessage, Instant now) {
        AiChatSession aiChatSession = new AiChatSession();
        aiChatSession.setUserId(userId);
        aiChatSession.setTitle(toTitle(userMessage));
        aiChatSession.setCreatedAt(now);
        aiChatSession.setUpdatedAt(now);
        return aiChatSessionRepository.save(aiChatSession);
    }

    private void pruneOldSessions(Long userId) {
        List<AiChatSession> staleAiChatSessions = aiChatSessionRepository.findRecentByUserId(userId,
                PageRequest.of(1, MAX_SESSIONS_PER_USER));
        if (!staleAiChatSessions.isEmpty()) {
            aiChatSessionRepository.deleteAll(staleAiChatSessions);
        }
    }

    private List<AiChatMessage> findLatestMessages(Long sessionId, int maxMessages) {
        return aiChatMessageRepository.findLatestBySessionId(sessionId, PageRequest.of(0, maxMessages));
    }

    private static List<AiChatMessage> chronological(List<AiChatMessage> newestFirstAiChatMessages) {
        List<AiChatMessage> aiChatMessages = new ArrayList<>(newestFirstAiChatMessages);
        Collections.reverse(aiChatMessages);
        return aiChatMessages;
    }

    private static AiChatMessage newMessage(
            Long sessionId, AiChatRole aiChatRole, String content, String sourcesJson, String cardsJson, Instant now) {
        AiChatMessage aiChatMessage = new AiChatMessage();
        aiChatMessage.setSessionId(sessionId);
        aiChatMessage.setRole(aiChatRole);
        aiChatMessage.setContent(content);
        aiChatMessage.setSourcesJson(sourcesJson);
        aiChatMessage.setCardsJson(cardsJson);
        aiChatMessage.setCreatedAt(now);
        return aiChatMessage;
    }

    static String toTitle(String userMessage) {
        String title = userMessage.replaceAll("\\s+", " ").strip();
        if (title.isEmpty()) {
            return "Cuộc trò chuyện";
        }
        return title.length() <= MAX_TITLE_LENGTH ? title : title.substring(0, MAX_TITLE_LENGTH - 3).strip() + "...";
    }

    private <T> String toJson(List<T> values, TypeReference<List<T>> typeReference) {
        try {
            return objectMapper.writerFor(typeReference).writeValueAsString(values == null ? List.of() : values);
        } catch (JsonProcessingException jsonProcessingException) {
            log.warn("Không ghi được dữ liệu JSON của tin nhắn trợ lý AI", jsonProcessingException);
            return EMPTY_JSON_ARRAY;
        }
    }

    private AiChatMessageResponse toMessageResponse(AiChatMessage aiChatMessage) {
        return new AiChatMessageResponse(
                aiChatMessage.getId(),
                aiChatMessage.getRole(),
                aiChatMessage.getContent(),
                fromJson(aiChatMessage.getSourcesJson(), SOURCES_TYPE),
                fromJson(aiChatMessage.getCardsJson(), CARDS_TYPE),
                aiChatMessage.getCreatedAt());
    }

    private <T> List<T> fromJson(String json, TypeReference<List<T>> typeReference) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, typeReference);
        } catch (JsonProcessingException jsonProcessingException) {
            log.warn("Không đọc được dữ liệu JSON của tin nhắn trợ lý AI", jsonProcessingException);
            return List.of();
        }
    }
}
