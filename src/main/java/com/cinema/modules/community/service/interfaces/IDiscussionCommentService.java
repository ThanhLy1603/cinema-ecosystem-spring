package com.cinema.modules.community.service.interfaces;

import com.cinema.common.response.PageResponse;
import com.cinema.modules.community.dto.request.DiscussionCommentRequest;
import com.cinema.modules.community.dto.response.AdminBlogCommentResponse;
import com.cinema.modules.community.dto.response.DiscussionCommentThreadResponse;
import com.cinema.modules.community.enums.DiscussionCommentStatus;

public interface IDiscussionCommentService {

    PageResponse<DiscussionCommentThreadResponse> findThreads(String slug, int page, int size);

    Long addComment(String slug, Long userId, DiscussionCommentRequest blogCommentRequest);

    PageResponse<DiscussionCommentThreadResponse> findReviewThreads(Long movieId, Long reviewId, int page, int size);

    Long addReviewComment(Long movieId, Long reviewId, Long userId, DiscussionCommentRequest discussionCommentRequest);

    PageResponse<AdminBlogCommentResponse> findModerationComments(Long postId, DiscussionCommentStatus status, int page, int size);

    void changeStatus(Long postId, Long commentId, DiscussionCommentStatus status);
}
