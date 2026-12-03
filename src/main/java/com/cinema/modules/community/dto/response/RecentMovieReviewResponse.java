package com.cinema.modules.community.dto.response;

public record RecentMovieReviewResponse(
        MovieReviewResponse review, String movieTitle, String movieSlug, String moviePosterUrl) {
}
