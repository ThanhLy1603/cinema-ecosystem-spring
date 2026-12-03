package com.cinema.modules.community.dto.response;

import com.cinema.modules.community.enums.DiscussionCommentStatus;

import java.time.Instant;

public record AdminBlogCommentResponse(
        Long id, Long parentId, String authorName, String content, DiscussionCommentStatus status, Instant createdAt) {
}
