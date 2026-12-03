package com.cinema.modules.community.dto.response;

import java.time.Instant;

public record DiscussionCommentResponse(
        Long id, Long parentId, int depth, String authorName, String content, boolean hidden, Instant createdAt) {
}
