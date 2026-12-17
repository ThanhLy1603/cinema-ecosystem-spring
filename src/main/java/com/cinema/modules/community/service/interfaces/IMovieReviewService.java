package com.cinema.modules.community.service.interfaces;

import com.cinema.common.response.PageResponse;
import com.cinema.modules.community.dto.request.MovieReviewRequest;
import com.cinema.modules.community.dto.response.MovieReviewResponse;
import com.cinema.modules.community.dto.response.RecentMovieReviewResponse;
import com.cinema.modules.community.dto.response.ReviewReactionResponse;
import com.cinema.modules.community.enums.ReviewReactionType;
import com.cinema.modules.community.enums.ReviewSort;

import java.util.Optional;

public interface IMovieReviewService {

    PageResponse<MovieReviewResponse> findReviews(
            Long movieId, Long viewerId, ReviewSort reviewSort, Integer rating, int page, int size);

    PageResponse<RecentMovieReviewResponse> findRecentReviews(
            Long movieId, Long viewerId, ReviewSort reviewSort, int page, int size);

    Optional<MovieReviewResponse> findOwnReview(Long movieId, Long userId);

    MovieReviewResponse createReview(Long movieId, Long userId, MovieReviewRequest movieReviewRequest);

    MovieReviewResponse updateReview(Long movieId, Long reviewId, Long userId, MovieReviewRequest movieReviewRequest);

    ReviewReactionResponse setReaction(Long movieId, Long reviewId, Long userId, ReviewReactionType reviewReactionType);

    ReviewReactionResponse removeReaction(Long movieId, Long reviewId, Long userId);
}
