package com.cinema.modules.community.repository.projection;

import com.cinema.modules.community.enums.DiscussionCommentStatus;

import java.time.Instant;

public record DiscussionCommentRow(
        Long id, Long rootId, Long parentId, Long userId, String content,
        DiscussionCommentStatus status, int depth, Instant createdAt) {
}
