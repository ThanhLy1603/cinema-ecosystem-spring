package com.cinema.modules.ai.service.interfaces;

import com.cinema.modules.ai.dto.request.AiChatRequest;
import com.cinema.modules.ai.dto.response.AiChatReplyResponse;
import com.cinema.modules.ai.dto.response.AiStatusResponse;

public interface IAiChatService {

    AiStatusResponse getStatus();

    AiChatReplyResponse chat(String clientKey, Long userId, AiChatRequest aiChatRequest);
}
