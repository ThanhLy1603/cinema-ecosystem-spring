package com.cinema.modules.community.dto.response;

import com.cinema.modules.community.enums.BlogPostStatus;

import java.time.Instant;

public record BlogPostSummaryResponse(
        Long id, String title, String slug, String summary, String thumbnailUrl,
        BlogPostStatus status, Instant createdAt, Instant publishedAt) {
}
