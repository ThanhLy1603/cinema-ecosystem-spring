package com.cinema.modules.community.service.interfaces;

import com.cinema.common.response.PageResponse;
import com.cinema.modules.community.dto.request.BlogPostRequest;
import com.cinema.modules.community.dto.request.BlogPostStatusRequest;
import com.cinema.modules.community.dto.request.BlogPostUpdateRequest;
import com.cinema.modules.community.dto.response.AdminBlogPostResponse;
import com.cinema.modules.community.dto.response.BlogPostDetailResponse;
import com.cinema.modules.community.dto.response.BlogPostSummaryResponse;
import com.cinema.modules.community.enums.BlogPostStatus;

public interface IBlogPostService {

    PageResponse<BlogPostSummaryResponse> findPublishedPosts(int page, int size);

    BlogPostDetailResponse getPublishedPost(String slug);

    PageResponse<BlogPostSummaryResponse> findAdminPosts(BlogPostStatus status, int page, int size);

    AdminBlogPostResponse getAdminPost(Long postId);

    AdminBlogPostResponse createDraft(Long authorId, BlogPostRequest blogPostRequest);

    AdminBlogPostResponse updatePost(Long postId, BlogPostUpdateRequest blogPostUpdateRequest);

    AdminBlogPostResponse changeStatus(Long postId, BlogPostStatusRequest blogPostStatusRequest);
}
