package com.cinema.modules.community.dto.response;

import java.util.List;

public record MovieReviewSummaryResponse(
        Long movieId,
        double averageRating,
        long reviewCount,
        long verifiedCount,
        List<RatingCountResponse> ratingCounts) {
}
