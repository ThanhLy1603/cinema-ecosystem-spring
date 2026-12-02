package com.cinema.modules.community.repository;

import com.cinema.modules.community.dto.response.MovieRatingSummaryResponse;
import com.cinema.modules.community.entity.MovieReview;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface MovieReviewRepository extends JpaRepository<MovieReview, Long> {

    @Query("select new com.cinema.modules.community.dto.response.MovieRatingSummaryResponse("
            + "movieReview.movieId, avg(movieReview.rating), count(movieReview)) "
            + "from MovieReview movieReview where movieReview.movieId in :movieIds "
            + "group by movieReview.movieId")
    List<MovieRatingSummaryResponse> summarizeByMovieIds(@Param("movieIds") Collection<Long> movieIds);

    @Query("""
            select movieReview from MovieReview movieReview where movieReview.movieId = :movieId
            order by movieReview.createdAt desc nulls last, movieReview.id desc
            """)
    Page<MovieReview> findRecentByMovieId(@Param("movieId") Long movieId, Pageable pageable);

    Optional<MovieReview> findByIdAndMovieId(Long reviewId, Long movieId);

    Optional<MovieReview> findByMovieIdAndUserId(Long movieId, Long userId);

    @Modifying
    @Query(value = """
            insert into movie_reviews (movie_id, user_id, rating, content, is_verified_buyer)
            values (:movieId, :userId, :rating, :content, :verifiedBuyer)
            on conflict on constraint uq_user_movie_review do nothing
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("movieId") Long movieId,
            @Param("userId") Long userId,
            @Param("rating") int rating,
            @Param("content") String content,
            @Param("verifiedBuyer") boolean verifiedBuyer);
}
