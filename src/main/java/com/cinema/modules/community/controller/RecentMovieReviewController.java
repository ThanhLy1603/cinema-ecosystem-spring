package com.cinema.modules.community.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.common.response.PageResponse;
import com.cinema.modules.auth.security.AuthenticatedUser;
import com.cinema.modules.community.dto.response.RecentMovieReviewResponse;
import com.cinema.modules.community.dto.response.ReviewedMovieResponse;
import com.cinema.modules.community.enums.ReviewSort;
import com.cinema.modules.community.service.interfaces.IMovieRatingService;
import com.cinema.modules.community.service.interfaces.IMovieReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/movies/public/reviews")
@RequiredArgsConstructor
public class RecentMovieReviewController {

    private final IMovieReviewService movieReviewService;
    private final IMovieRatingService movieRatingService;

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<RecentMovieReviewResponse>>> findRecentReviews(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @RequestParam(required = false) Long movieId,
            @RequestParam(defaultValue = "NEWEST") ReviewSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Long viewerId = authenticatedUser == null ? null : authenticatedUser.userId();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(movieReviewService.findRecentReviews(movieId, viewerId, sort, page, size)));
    }

    @GetMapping("/top-movies")
    public ResponseEntity<ApiResponse<List<ReviewedMovieResponse>>> findMostReviewedMovies(
            @RequestParam(defaultValue = "5") int limit) {
        return ResponseEntity.ok(ApiResponse.success(movieRatingService.findMostReviewedMovies(limit)));
    }
}
