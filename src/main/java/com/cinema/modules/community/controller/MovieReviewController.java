package com.cinema.modules.community.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.common.response.PageResponse;
import com.cinema.modules.auth.security.AuthenticatedUser;
import com.cinema.modules.community.dto.request.MovieReviewRequest;
import com.cinema.modules.community.dto.request.ReviewReactionRequest;
import com.cinema.modules.community.dto.response.MovieReviewResponse;
import com.cinema.modules.community.dto.response.MovieReviewSummaryResponse;
import com.cinema.modules.community.dto.response.ReviewReactionResponse;
import com.cinema.modules.community.enums.ReviewSort;
import com.cinema.modules.community.service.interfaces.IMovieRatingService;
import com.cinema.modules.community.service.interfaces.IMovieReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/movies/{movieId}/reviews")
@RequiredArgsConstructor
public class MovieReviewController {

    private final IMovieReviewService movieReviewService;
    private final IMovieRatingService movieRatingService;

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<MovieReviewResponse>>> findReviews(
            @PathVariable Long movieId,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @RequestParam(defaultValue = "NEWEST") ReviewSort sort,
            @RequestParam(required = false) Integer rating,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Long viewerId = authenticatedUser == null ? null : authenticatedUser.userId();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(movieReviewService.findReviews(movieId, viewerId, sort, rating, page, size)));
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<MovieReviewSummaryResponse>> findSummary(@PathVariable Long movieId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(movieRatingService.findReviewSummary(movieId)));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<MovieReviewResponse>> findOwnReview(
            @PathVariable Long movieId, @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(
                movieReviewService.findOwnReview(movieId, authenticatedUser.userId()).orElse(null)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<MovieReviewResponse>> createReview(
            @PathVariable Long movieId,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Valid @RequestBody MovieReviewRequest movieReviewRequest) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã gửi đánh giá",
                movieReviewService.createReview(movieId, authenticatedUser.userId(), movieReviewRequest)));
    }

    @PutMapping("/{reviewId}")
    public ResponseEntity<ApiResponse<MovieReviewResponse>> updateReview(
            @PathVariable Long movieId,
            @PathVariable Long reviewId,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Valid @RequestBody MovieReviewRequest movieReviewRequest) {
        return ResponseEntity.ok(ApiResponse.success("Đã cập nhật đánh giá",
                movieReviewService.updateReview(movieId, reviewId, authenticatedUser.userId(), movieReviewRequest)));
    }

    @PutMapping("/{reviewId}/reaction")
    public ResponseEntity<ApiResponse<ReviewReactionResponse>> setReaction(
            @PathVariable Long movieId,
            @PathVariable Long reviewId,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Valid @RequestBody ReviewReactionRequest reviewReactionRequest) {
        return ResponseEntity.ok(ApiResponse.success(movieReviewService.setReaction(
                movieId, reviewId, authenticatedUser.userId(), reviewReactionRequest.reactionType())));
    }

    @DeleteMapping("/{reviewId}/reaction")
    public ResponseEntity<ApiResponse<ReviewReactionResponse>> removeReaction(
            @PathVariable Long movieId,
            @PathVariable Long reviewId,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return ResponseEntity.ok(ApiResponse.success(
                movieReviewService.removeReaction(movieId, reviewId, authenticatedUser.userId())));
    }
}
