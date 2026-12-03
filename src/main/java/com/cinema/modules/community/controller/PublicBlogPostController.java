package com.cinema.modules.community.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.common.response.PageResponse;
import com.cinema.modules.community.dto.response.BlogPostDetailResponse;
import com.cinema.modules.community.dto.response.BlogPostSummaryResponse;
import com.cinema.modules.community.service.interfaces.IBlogPostService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/community/blog")
@RequiredArgsConstructor
public class PublicBlogPostController {

    private final IBlogPostService blogPostService;

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<BlogPostSummaryResponse>>> findPublishedPosts(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        return ResponseEntity.ok(ApiResponse.success(blogPostService.findPublishedPosts(page, size)));
    }

    @GetMapping("/{slug}")
    public ResponseEntity<ApiResponse<BlogPostDetailResponse>> getPublishedPost(@PathVariable String slug) {
        return ResponseEntity.ok(ApiResponse.success(blogPostService.getPublishedPost(slug)));
    }
}
