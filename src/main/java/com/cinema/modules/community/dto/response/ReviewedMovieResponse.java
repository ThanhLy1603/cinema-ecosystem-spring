package com.cinema.modules.community.dto.response;

public record ReviewedMovieResponse(
        Long movieId,
        String title,
        String slug,
        String posterUrl,
        double averageRating,
        long reviewCount) {
}
