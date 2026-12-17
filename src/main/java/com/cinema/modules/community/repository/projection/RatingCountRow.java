package com.cinema.modules.community.repository.projection;

public record RatingCountRow(int rating, long reviewCount, long verifiedCount) {
}
