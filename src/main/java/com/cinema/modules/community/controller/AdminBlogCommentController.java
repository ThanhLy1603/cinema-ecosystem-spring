package com.cinema.modules.community.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.common.response.PageResponse;
import com.cinema.modules.community.dto.request.BlogCommentStatusRequest;
import com.cinema.modules.community.dto.response.AdminBlogCommentResponse;
import com.cinema.modules.community.enums.DiscussionCommentStatus;
import com.cinema.modules.community.service.interfaces.IDiscussionCommentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/community/blog/{postId}/comments")
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
@RequiredArgsConstructor
public class AdminBlogCommentController {

    private final IDiscussionCommentService discussionCommentService;

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<AdminBlogCommentResponse>>> findComments(
            @PathVariable Long postId, @RequestParam(required = false) DiscussionCommentStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(discussionCommentService.findModerationComments(postId, status, page, size)));
    }

    @PutMapping("/{commentId}/status")
    public ResponseEntity<ApiResponse<Void>> changeStatus(@PathVariable Long postId, @PathVariable Long commentId,
                                                          @Valid @RequestBody BlogCommentStatusRequest blogCommentStatusRequest) {
        DiscussionCommentStatus status = blogCommentStatusRequest.status();
        discussionCommentService.changeStatus(postId, commentId, status);
        String message = status == DiscussionCommentStatus.HIDDEN ? "Đã ẩn bình luận" : "Đã hiện lại bình luận";
        return ResponseEntity.ok(ApiResponse.success(message, null));
    }
}
