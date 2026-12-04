package com.cinema.modules.community.service;

import com.cinema.common.exception.AppException;
import com.cinema.common.response.PageResponse;
import com.cinema.common.util.SlugGenerator;
import com.cinema.modules.auth.service.interfaces.IUserQueryService;
import com.cinema.modules.community.dto.request.BlogPostRequest;
import com.cinema.modules.community.dto.request.BlogPostStatusRequest;
import com.cinema.modules.community.dto.request.BlogPostUpdateRequest;
import com.cinema.modules.community.dto.response.AdminBlogPostResponse;
import com.cinema.modules.community.dto.response.BlogPostDetailResponse;
import com.cinema.modules.community.dto.response.BlogPostSummaryResponse;
import com.cinema.modules.community.entity.BlogPost;
import com.cinema.modules.community.enums.BlogPostStatus;
import com.cinema.modules.community.repository.jpa.BlogPostRepository;
import com.cinema.modules.community.service.interfaces.IBlogPostService;
import com.cinema.modules.community.util.BlogContent;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BlogPostService implements IBlogPostService {

    private static final int DEFAULT_PAGE_SIZE = 12;
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_SLUG_BASE_LENGTH = 180;
    private static final int MAX_SLUG_ATTEMPTS = 50;

    private final BlogPostRepository blogPostRepository;
    private final IUserQueryService userQueryService;
    private final BlogContent blogContent;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BlogPostSummaryResponse> findPublishedPosts(int page, int size) {
        Page<BlogPostSummaryResponse> blogPostPage = blogPostRepository.findAllProjectedByStatus(
                BlogPostStatus.PUBLISHED, pageRequest(page, size, Sort.by(Sort.Direction.DESC, "publishedAt", "id")));
        return PageResponse.of(blogPostPage, blogPostPage.getContent());
    }

    @Override
    @Transactional(readOnly = true)
    public BlogPostDetailResponse getPublishedPost(String slug) {
        return toDetail(blogPostRepository.findBySlugAndStatus(slug, BlogPostStatus.PUBLISHED)
                .orElseThrow(BlogPostService::postNotFound));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BlogPostSummaryResponse> findAdminPosts(BlogPostStatus status, int page, int size) {
        PageRequest pageRequest = pageRequest(page, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<BlogPostSummaryResponse> blogPostPage = status == null
                ? blogPostRepository.findAllProjectedBy(pageRequest)
                : blogPostRepository.findAllProjectedByStatus(status, pageRequest);
        return PageResponse.of(blogPostPage, blogPostPage.getContent());
    }

    @Override
    @Transactional(readOnly = true)
    public AdminBlogPostResponse getAdminPost(Long postId) {
        return toAdminResponse(requirePost(postId));
    }

    @Override
    @Transactional
    public AdminBlogPostResponse createDraft(Long authorId, BlogPostRequest blogPostRequest) {
        String title = blogPostRequest.title().strip();
        String summary = optionalText(blogPostRequest.summary());
        String thumbnailUrl = normalizeThumbnail(blogPostRequest.thumbnailUrl());
        String content = blogContent.normalize(blogPostRequest.content()).toString();
        String baseSlug = SlugGenerator.toSlug(title, "bai-viet");
        if (baseSlug.length() > MAX_SLUG_BASE_LENGTH) {
            baseSlug = baseSlug.substring(0, MAX_SLUG_BASE_LENGTH).replaceFirst("-+$", "");
        }
        Instant createdAt = clock.instant();
        for (int attempt = 1; attempt <= MAX_SLUG_ATTEMPTS; attempt++) {
            String slug = attempt == 1 ? baseSlug : baseSlug + "-" + attempt;
            if (blogPostRepository.insertDraft(authorId, title, slug, summary, thumbnailUrl, content, createdAt) == 1) {
                return toAdminResponse(blogPostRepository.findBySlugAndStatus(slug, BlogPostStatus.DRAFT).orElseThrow());
            }
        }
        throw new AppException("Không tạo được đường dẫn bài viết. Hãy thử tiêu đề khác.", HttpStatus.CONFLICT, "BLOG_SLUG_EXHAUSTED");
    }

    @Override
    @Transactional
    public AdminBlogPostResponse updatePost(Long postId, BlogPostUpdateRequest blogPostUpdateRequest) {
        BlogPost blogPost = requirePost(postId);
        requireVersion(blogPost, blogPostUpdateRequest.version());
        BlogPostRequest blogPostRequest = blogPostUpdateRequest.post();
        JsonNode content = blogContent.normalize(blogPostRequest.content());
        if (blogPost.getStatus() == BlogPostStatus.PUBLISHED) {
            requirePublishable(content);
        }
        blogPost.setTitle(blogPostRequest.title().strip());
        blogPost.setSummary(optionalText(blogPostRequest.summary()));
        blogPost.setThumbnailUrl(normalizeThumbnail(blogPostRequest.thumbnailUrl()));
        blogPost.setContent(content.toString());
        return toAdminResponse(blogPostRepository.saveAndFlush(blogPost));
    }

    @Override
    @Transactional
    public AdminBlogPostResponse changeStatus(Long postId, BlogPostStatusRequest blogPostStatusRequest) {
        BlogPost blogPost = requirePost(postId);
        requireVersion(blogPost, blogPostStatusRequest.version());
        BlogPostStatus status = blogPostStatusRequest.status();
        if (status == BlogPostStatus.DRAFT) {
            throw new AppException("Hãy chọn xuất bản hoặc lưu trữ bài viết", HttpStatus.BAD_REQUEST, "INVALID_BLOG_STATUS");
        }
        if (status == BlogPostStatus.PUBLISHED) {
            requirePublishable(blogContent.readStored(blogPost.getContent()));
            if (blogPost.getPublishedAt() == null) {
                blogPost.setPublishedAt(clock.instant());
            }
        }
        blogPost.setStatus(status);
        return toAdminResponse(blogPostRepository.saveAndFlush(blogPost));
    }

    private BlogPost requirePost(Long postId) {
        return blogPostRepository.findById(postId).orElseThrow(BlogPostService::postNotFound);
    }

    private AdminBlogPostResponse toAdminResponse(BlogPost blogPost) {
        return new AdminBlogPostResponse(toDetail(blogPost), blogPost.getVersion());
    }

    private BlogPostDetailResponse toDetail(BlogPost blogPost) {
        BlogPostSummaryResponse blogPostSummaryResponse = new BlogPostSummaryResponse(
                blogPost.getId(), blogPost.getTitle(), blogPost.getSlug(), blogPost.getSummary(), blogPost.getThumbnailUrl(),
                blogPost.getStatus(), blogPost.getCreatedAt(), blogPost.getPublishedAt());
        String authorName = userQueryService.findDisplayNames(List.of(blogPost.getAuthorId())).get(blogPost.getAuthorId());
        return new BlogPostDetailResponse(blogPostSummaryResponse, blogContent.readStored(blogPost.getContent()), authorName);
    }

    private static PageRequest pageRequest(int page, int size, Sort sort) {
        int pageIndex = Math.max(page, 0);
        int pageSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        if ((long) pageIndex * pageSize > Integer.MAX_VALUE) {
            throw new AppException("Số trang vượt quá giới hạn", HttpStatus.BAD_REQUEST, "INVALID_PARAMETER");
        }
        return PageRequest.of(pageIndex, pageSize, sort);
    }

    private static String optionalText(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static String normalizeThumbnail(String thumbnailUrl) {
        String url = optionalText(thumbnailUrl);
        if (url != null && !BlogContent.isWebUrl(url)) {
            throw new AppException("URL ảnh bìa phải dùng HTTP hoặc HTTPS", HttpStatus.BAD_REQUEST, "INVALID_BLOG_THUMBNAIL");
        }
        return url;
    }

    private static void requireVersion(BlogPost blogPost, long version) {
        if (blogPost.getVersion() != version) {
            throw new AppException("Bài viết vừa thay đổi. Hãy tải bản mới nhất trước khi lưu.",
                    HttpStatus.CONFLICT, "CONCURRENT_MODIFICATION");
        }
    }

    private static void requirePublishable(JsonNode content) {
        if (!BlogContent.hasText(content)) {
            throw new AppException("Hãy nhập nội dung trước khi xuất bản", HttpStatus.BAD_REQUEST, "BLOG_CONTENT_REQUIRED");
        }
    }

    private static AppException postNotFound() {
        return new AppException("Không tìm thấy bài viết", HttpStatus.NOT_FOUND, "BLOG_POST_NOT_FOUND");
    }
}
