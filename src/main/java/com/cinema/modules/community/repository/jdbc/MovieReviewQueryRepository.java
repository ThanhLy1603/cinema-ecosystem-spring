package com.cinema.modules.community.repository.jdbc;

import com.cinema.modules.community.enums.ReviewSort;
import com.cinema.modules.community.repository.projection.RatingCountRow;
import com.cinema.modules.community.repository.projection.ReviewedMovieRow;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class MovieReviewQueryRepository {

    private static final String PUBLIC_REVIEW_SOURCE = """
            from movie_reviews movie_review
            join movies movie on movie.id = movie_review.movie_id
            """;

    private static final String PUBLIC_REVIEW_FILTER = """
            where movie.is_deleted = false and movie.status <> 'DRAFT'
              and (cast(:movieId as bigint) is null or movie_review.movie_id = :movieId)
              and (cast(:rating as integer) is null or movie_review.rating = :rating)
            """;

    private static final String HELPFUL_SCORE_JOIN = """
            left join lateral (
                select count(*) filter (where review_reaction.reaction_type = 'LIKE')
                     - count(*) filter (where review_reaction.reaction_type = 'DISLIKE') as score
                from review_reactions review_reaction where review_reaction.review_id = movie_review.id
            ) helpful_score on true
            """;

    private static final String NEWEST_ORDER = "movie_review.created_at desc nulls last, movie_review.id desc";

    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    public List<Long> findReviewIds(Long movieId, Integer rating, ReviewSort reviewSort, int limit, long offset) {
        String helpfulJoin = reviewSort == ReviewSort.HELPFUL ? HELPFUL_SCORE_JOIN : "";
        return namedParameterJdbcTemplate.queryForList(
                "select movie_review.id " + PUBLIC_REVIEW_SOURCE + helpfulJoin + PUBLIC_REVIEW_FILTER
                        + " order by " + orderBy(reviewSort) + " limit :limit offset :offset",
                filterParameters(movieId, rating).addValue("limit", limit).addValue("offset", offset), Long.class);
    }

    public long countReviews(Long movieId, Integer rating) {
        Long reviewCount = namedParameterJdbcTemplate.queryForObject(
                "select count(*) " + PUBLIC_REVIEW_SOURCE + PUBLIC_REVIEW_FILTER, filterParameters(movieId, rating), Long.class);
        return reviewCount == null ? 0 : reviewCount;
    }

    public Map<Long, Long> countActiveComments(Collection<Long> reviewIds) {
        if (reviewIds.isEmpty()) {
            return Map.of();
        }
        return namedParameterJdbcTemplate.query("""
                select movie_review_comment.review_id, count(*) as comment_count
                from movie_review_comments movie_review_comment
                where movie_review_comment.review_id in (:reviewIds) and movie_review_comment.status = 'ACTIVE'
                group by movie_review_comment.review_id
                """, new MapSqlParameterSource("reviewIds", reviewIds), resultSet -> {
            Map<Long, Long> commentCounts = new HashMap<>();
            while (resultSet.next()) {
                commentCounts.put(resultSet.getLong("review_id"), resultSet.getLong("comment_count"));
            }
            return commentCounts;
        });
    }

    public List<RatingCountRow> countByRating(Long movieId) {
        return namedParameterJdbcTemplate.query("""
                select movie_review.rating, count(*) as review_count,
                       count(*) filter (where movie_review.is_verified_buyer) as verified_count
                from movie_reviews movie_review
                where movie_review.movie_id = :movieId
                group by movie_review.rating
                """, new MapSqlParameterSource("movieId", movieId), (resultSet, rowNumber) -> new RatingCountRow(
                resultSet.getInt("rating"), resultSet.getLong("review_count"), resultSet.getLong("verified_count")));
    }

    public List<ReviewedMovieRow> findMostReviewedMovies(int limit) {
        return namedParameterJdbcTemplate.query("""
                select movie_review.movie_id, avg(movie_review.rating) as average_rating, count(*) as review_count
                from movie_reviews movie_review
                join movies movie on movie.id = movie_review.movie_id
                where movie.is_deleted = false and movie.status <> 'DRAFT'
                group by movie_review.movie_id
                order by review_count desc, average_rating desc, movie_review.movie_id desc
                limit :limit
                """, new MapSqlParameterSource("limit", limit), (resultSet, rowNumber) -> new ReviewedMovieRow(
                resultSet.getLong("movie_id"), resultSet.getDouble("average_rating"), resultSet.getLong("review_count")));
    }

    private static String orderBy(ReviewSort reviewSort) {
        return switch (reviewSort) {
            case NEWEST -> NEWEST_ORDER;
            case HELPFUL -> "coalesce(helpful_score.score, 0) desc, " + NEWEST_ORDER;
            case HIGHEST -> "movie_review.rating desc, " + NEWEST_ORDER;
            case LOWEST -> "movie_review.rating asc, " + NEWEST_ORDER;
        };
    }

    private static MapSqlParameterSource filterParameters(Long movieId, Integer rating) {
        return new MapSqlParameterSource().addValue("movieId", movieId, Types.BIGINT)
                .addValue("rating", rating, Types.INTEGER);
    }
}
