package com.cinema.modules.ai.tool;

import com.cinema.modules.ai.dto.response.AiChatCardResponse;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class AiToolSession {

    static final int MAX_CARDS = 4;

    private final Map<String, AiChatCardResponse> cardsByKey = new LinkedHashMap<>();
    private final Set<String> executedToolCallKeys = new HashSet<>();

    public void addCard(AiChatCardResponse aiChatCardResponse) {
        cardsByKey.remove(aiChatCardResponse.cardKey());
        cardsByKey.put(aiChatCardResponse.cardKey(), aiChatCardResponse);
        while (cardsByKey.size() > MAX_CARDS) {
            cardsByKey.remove(cardsByKey.keySet().iterator().next());
        }
    }

    public List<AiChatCardResponse> cards() {
        return List.copyOf(new ArrayList<>(cardsByKey.values()));
    }

    public boolean markExecuted(String toolCallKey) {
        return executedToolCallKeys.add(toolCallKey);
    }
}
