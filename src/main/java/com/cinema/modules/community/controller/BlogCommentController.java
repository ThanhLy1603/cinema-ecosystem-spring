package com.cinema.modules.community.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.common.response.PageResponse;
import com.cinema.modules.auth.security.AuthenticatedUser;
import com.cinema.modules.community.dto.request.DiscussionCommentRequest;
import com.cinema.modules.community.dto.response.DiscussionCommentThreadResponse;
import com.cinema.modules.community.service.interfaces.IDiscussionCommentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/community/blog/{slug}/comments")
@RequiredArgsConstructor
public class BlogCommentController {

    private final IDiscussionCommentService discussionCommentService;

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<DiscussionCommentThreadResponse>>> findThreads(
            @PathVariable String slug, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "8") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(discussionCommentService.findThreads(slug, page, size)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Long>> addComment(
            @PathVariable String slug, @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Valid @RequestBody DiscussionCommentRequest blogCommentRequest) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã gửi bình luận",
                discussionCommentService.addComment(slug, authenticatedUser.userId(), blogCommentRequest)));
    }
}
