package com.cinema.modules.ai.dto.response;

import java.time.Instant;

public record AiChatSessionResponse(Long id, String title, Instant createdAt, Instant updatedAt) {
}
