package com.cinema.modules.community.dto.response;

import java.time.Instant;

public record MovieReviewResponse(
        Long id,
        Long movieId,
        String authorName,
        int rating,
        String content,
        boolean verifiedBuyer,
        boolean ownReview,
        Instant createdAt,
        ReviewReactionResponse reactions,
        long commentCount) {
}
