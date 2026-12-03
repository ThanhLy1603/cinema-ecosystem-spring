package com.cinema.modules.community.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.common.response.PageResponse;
import com.cinema.modules.community.dto.response.RecentMovieReviewResponse;
import com.cinema.modules.community.service.interfaces.IMovieReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/movies/public/reviews")
@RequiredArgsConstructor
public class RecentMovieReviewController {

    private final IMovieReviewService movieReviewService;

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<RecentMovieReviewResponse>>> findRecentReviews(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(movieReviewService.findRecentReviews(page, size)));
    }
}
