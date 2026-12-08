package com.cinema.modules.ai.service.interfaces;

import com.cinema.modules.ai.dto.request.AiChatHistoryMessageRequest;
import com.cinema.modules.ai.dto.response.AiChatMessageResponse;
import com.cinema.modules.ai.dto.response.AiChatReplyResponse;
import com.cinema.modules.ai.dto.response.AiChatSessionResponse;

import java.util.List;

public interface IAiChatHistoryService {

    List<AiChatSessionResponse> listSessions(Long userId);

    List<AiChatMessageResponse> getMessages(Long userId, Long sessionId);

    void deleteSession(Long userId, Long sessionId);

    List<AiChatHistoryMessageRequest> loadRecentHistory(Long userId, Long sessionId, int maxMessages);

    Long saveExchange(Long userId, Long sessionId, String userMessage, AiChatReplyResponse aiChatReplyResponse);
}
