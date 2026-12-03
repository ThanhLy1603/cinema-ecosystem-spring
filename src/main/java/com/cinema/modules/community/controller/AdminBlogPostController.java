package com.cinema.modules.community.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.common.response.PageResponse;
import com.cinema.modules.auth.security.AuthenticatedUser;
import com.cinema.modules.community.dto.request.BlogPostRequest;
import com.cinema.modules.community.dto.request.BlogPostStatusRequest;
import com.cinema.modules.community.dto.request.BlogPostUpdateRequest;
import com.cinema.modules.community.dto.response.AdminBlogPostResponse;
import com.cinema.modules.community.dto.response.BlogPostSummaryResponse;
import com.cinema.modules.community.enums.BlogPostStatus;
import com.cinema.modules.community.service.interfaces.IBlogPostService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/community/blog")
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
@RequiredArgsConstructor
public class AdminBlogPostController {

    private final IBlogPostService blogPostService;

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<BlogPostSummaryResponse>>> findPosts(
            @RequestParam(required = false) BlogPostStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        return ResponseEntity.ok(ApiResponse.success(blogPostService.findAdminPosts(status, page, size)));
    }

    @GetMapping("/{postId}")
    public ResponseEntity<ApiResponse<AdminBlogPostResponse>> getPost(@PathVariable Long postId) {
        return ResponseEntity.ok(ApiResponse.success(blogPostService.getAdminPost(postId)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AdminBlogPostResponse>> createDraft(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser, @Valid @RequestBody BlogPostRequest blogPostRequest) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã lưu bản nháp",
                blogPostService.createDraft(authenticatedUser.userId(), blogPostRequest)));
    }

    @PutMapping("/{postId}")
    public ResponseEntity<ApiResponse<AdminBlogPostResponse>> updatePost(
            @PathVariable Long postId, @Valid @RequestBody BlogPostUpdateRequest blogPostUpdateRequest) {
        return ResponseEntity.ok(ApiResponse.success("Đã lưu bài viết", blogPostService.updatePost(postId, blogPostUpdateRequest)));
    }

    @PutMapping("/{postId}/status")
    public ResponseEntity<ApiResponse<AdminBlogPostResponse>> changeStatus(
            @PathVariable Long postId, @Valid @RequestBody BlogPostStatusRequest blogPostStatusRequest) {
        return ResponseEntity.ok(ApiResponse.success(blogPostService.changeStatus(postId, blogPostStatusRequest)));
    }
}
