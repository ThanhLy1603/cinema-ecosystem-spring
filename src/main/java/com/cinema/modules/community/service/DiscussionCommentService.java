package com.cinema.modules.community.service;

import com.cinema.common.exception.AppException;
import com.cinema.common.response.PageResponse;
import com.cinema.modules.auth.service.interfaces.IUserQueryService;
import com.cinema.modules.community.dto.request.DiscussionCommentRequest;
import com.cinema.modules.community.dto.response.AdminBlogCommentResponse;
import com.cinema.modules.community.dto.response.DiscussionCommentResponse;
import com.cinema.modules.community.dto.response.DiscussionCommentThreadResponse;
import com.cinema.modules.community.enums.BlogPostStatus;
import com.cinema.modules.community.enums.DiscussionCommentStatus;
import com.cinema.modules.community.repository.enums.DiscussionTarget;
import com.cinema.modules.community.repository.jdbc.DiscussionCommentRepository;
import com.cinema.modules.community.repository.jpa.BlogPostRepository;
import com.cinema.modules.community.repository.jpa.MovieReviewRepository;
import com.cinema.modules.community.repository.projection.DiscussionCommentRow;
import com.cinema.modules.community.service.interfaces.IDiscussionCommentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class DiscussionCommentService implements IDiscussionCommentService {

    private static final int DEFAULT_THREAD_SIZE = 8;
    private static final int MAX_THREAD_SIZE = 20;
    private static final int DEFAULT_MODERATION_SIZE = 20;
    private static final int MAX_MODERATION_SIZE = 100;

    private final BlogPostRepository blogPostRepository;
    private final MovieReviewRepository movieReviewRepository;
    private final DiscussionCommentRepository discussionCommentRepository;
    private final IUserQueryService userQueryService;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<DiscussionCommentThreadResponse> findThreads(String slug, int page, int size) {
        Long postId = blogPostRepository.findIdBySlugAndStatus(slug, BlogPostStatus.PUBLISHED)
                .orElseThrow(DiscussionCommentService::postNotFound);
        return loadThreads(DiscussionTarget.BLOG_POST, postId, page, size);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<DiscussionCommentThreadResponse> findReviewThreads(Long movieId, Long reviewId, int page, int size) {
        Long ownerId = movieReviewRepository.findPublicReviewId(movieId, reviewId).orElseThrow(DiscussionCommentService::reviewNotFound);
        return loadThreads(DiscussionTarget.MOVIE_REVIEW, ownerId, page, size);
    }

    private PageResponse<DiscussionCommentThreadResponse> loadThreads(DiscussionTarget discussionTarget, Long ownerId, int page, int size) {
        int pageIndex = Math.max(page, 0);
        int pageSize = size <= 0 ? DEFAULT_THREAD_SIZE : Math.min(size, MAX_THREAD_SIZE);
        long totalThreads = discussionCommentRepository.countThreads(discussionTarget, ownerId);
        List<DiscussionCommentRow> discussionCommentRows = discussionCommentRepository.findThreads(
                discussionTarget, ownerId, pageSize, (long) pageIndex * pageSize);
        Map<Long, String> authorNames = findAuthorNames(discussionCommentRows);
        Map<Long, List<DiscussionCommentResponse>> threads = new LinkedHashMap<>();
        for (DiscussionCommentRow discussionCommentRow : discussionCommentRows) {
            boolean hidden = discussionCommentRow.status() == DiscussionCommentStatus.HIDDEN;
            DiscussionCommentResponse discussionCommentResponse = new DiscussionCommentResponse(
                    discussionCommentRow.id(), discussionCommentRow.parentId(), discussionCommentRow.depth(),
                    hidden ? null : authorNames.get(discussionCommentRow.userId()),
                    hidden ? null : discussionCommentRow.content(), hidden, discussionCommentRow.createdAt());
            threads.computeIfAbsent(discussionCommentRow.rootId(), rootId -> new ArrayList<>()).add(discussionCommentResponse);
        }
        List<DiscussionCommentThreadResponse> discussionCommentThreadResponses = threads.entrySet().stream()
                .map(entry -> new DiscussionCommentThreadResponse(entry.getKey(), entry.getValue())).toList();
        return toPage(discussionCommentThreadResponses, pageIndex, pageSize, totalThreads);
    }

    @Override
    @Transactional
    public Long addComment(String slug, Long userId, DiscussionCommentRequest blogCommentRequest) {
        Long postId = blogPostRepository.findPublishedIdForComment(slug).orElseThrow(DiscussionCommentService::postNotFound);
        return addComment(DiscussionTarget.BLOG_POST, postId, userId, blogCommentRequest);
    }

    @Override
    @Transactional
    public Long addReviewComment(Long movieId, Long reviewId, Long userId, DiscussionCommentRequest discussionCommentRequest) {
        Long ownerId = movieReviewRepository.lockPublicReviewId(movieId, reviewId).orElseThrow(DiscussionCommentService::reviewNotFound);
        return addComment(DiscussionTarget.MOVIE_REVIEW, ownerId, userId, discussionCommentRequest);
    }

    private Long addComment(DiscussionTarget discussionTarget, Long ownerId, Long userId, DiscussionCommentRequest discussionCommentRequest) {
        Long parentId = discussionCommentRequest.parentId();
        String content = discussionCommentRequest.content().strip();
        if (parentId != null && !discussionCommentRepository.lockActiveParent(discussionTarget, ownerId, parentId)) {
            return discussionCommentRepository.findMatchingRequest(discussionTarget, ownerId, userId, parentId,
                            discussionCommentRequest.requestId(), content)
                    .orElseThrow(() -> new AppException("Bình luận được trả lời không còn khả dụng", HttpStatus.NOT_FOUND,
                            discussionTarget.getErrorPrefix() + "_PARENT_UNAVAILABLE"));
        }
        return discussionCommentRepository.insertIfNew(discussionTarget, ownerId, userId, parentId, discussionCommentRequest.requestId(), content)
                .or(() -> discussionCommentRepository.findMatchingRequest(discussionTarget, ownerId, userId, parentId,
                        discussionCommentRequest.requestId(), content))
                .orElseThrow(() -> new AppException("Mã gửi bình luận đã được dùng cho nội dung khác", HttpStatus.CONFLICT,
                        discussionTarget.getErrorPrefix() + "_REQUEST_CONFLICT"));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<AdminBlogCommentResponse> findModerationComments(Long postId, DiscussionCommentStatus status, int page, int size) {
        requirePost(postId);
        int pageIndex = Math.max(page, 0);
        int pageSize = size <= 0 ? DEFAULT_MODERATION_SIZE : Math.min(size, MAX_MODERATION_SIZE);
        long totalComments = discussionCommentRepository.countModerationComments(postId, status);
        List<DiscussionCommentRow> blogCommentRows = discussionCommentRepository.findModerationComments(postId, status, pageSize,
                (long) pageIndex * pageSize);
        Map<Long, String> authorNames = findAuthorNames(blogCommentRows);
        List<AdminBlogCommentResponse> adminBlogCommentResponses = blogCommentRows.stream()
                .map(blogCommentRow -> new AdminBlogCommentResponse(blogCommentRow.id(), blogCommentRow.parentId(),
                        authorNames.get(blogCommentRow.userId()), blogCommentRow.content(), blogCommentRow.status(), blogCommentRow.createdAt()))
                .toList();
        return toPage(adminBlogCommentResponses, pageIndex, pageSize, totalComments);
    }

    @Override
    @Transactional
    public void changeStatus(Long postId, Long commentId, DiscussionCommentStatus status) {
        requirePost(postId);
        if (!discussionCommentRepository.updateStatus(postId, commentId, status)) {
            throw new AppException("Không tìm thấy bình luận", HttpStatus.NOT_FOUND, "BLOG_COMMENT_NOT_FOUND");
        }
    }

    private void requirePost(Long postId) {
        if (!blogPostRepository.existsById(postId)) {
            throw postNotFound();
        }
    }

    private Map<Long, String> findAuthorNames(List<DiscussionCommentRow> blogCommentRows) {
        return userQueryService.findDisplayNames(blogCommentRows.stream().map(DiscussionCommentRow::userId)
                .filter(Objects::nonNull).distinct().toList());
    }

    private static <T> PageResponse<T> toPage(List<T> content, int page, int size, long totalElements) {
        return new PageResponse<>(content, page, size, totalElements, (int) Math.min(Math.ceilDiv(totalElements, size), Integer.MAX_VALUE));
    }

    private static AppException postNotFound() {
        return new AppException("Không tìm thấy bài viết", HttpStatus.NOT_FOUND, "BLOG_POST_NOT_FOUND");
    }

    private static AppException reviewNotFound() {
        return new AppException("Không tìm thấy đánh giá", HttpStatus.NOT_FOUND, "MOVIE_REVIEW_NOT_FOUND");
    }
}
