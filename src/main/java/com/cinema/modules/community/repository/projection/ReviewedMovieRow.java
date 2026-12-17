package com.cinema.modules.community.repository.projection;

public record ReviewedMovieRow(Long movieId, double averageRating, long reviewCount) {
}
