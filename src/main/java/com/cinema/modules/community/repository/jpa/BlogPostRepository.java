package com.cinema.modules.community.repository.jpa;

import com.cinema.modules.community.dto.response.BlogPostSummaryResponse;
import com.cinema.modules.community.entity.BlogPost;
import com.cinema.modules.community.enums.BlogPostStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

@Repository
public interface BlogPostRepository extends JpaRepository<BlogPost, Long> {

    Page<BlogPostSummaryResponse> findAllProjectedBy(Pageable pageable);

    Page<BlogPostSummaryResponse> findAllProjectedByStatus(BlogPostStatus status, Pageable pageable);

    Optional<BlogPost> findBySlugAndStatus(String slug, BlogPostStatus status);

    @Query("select blogPost.id from BlogPost blogPost where blogPost.slug = :slug and blogPost.status = :status")
    Optional<Long> findIdBySlugAndStatus(@Param("slug") String slug, @Param("status") BlogPostStatus status);

    @Query(value = "select id from blog_posts where slug = :slug and status = 'PUBLISHED' for share", nativeQuery = true)
    Optional<Long> findPublishedIdForComment(@Param("slug") String slug);

    @Modifying
    @Query(value = """
            insert into blog_posts (author_id, title, slug, summary, thumbnail_url, content, status, created_at, published_at)
            values (:authorId, :title, :slug, :summary, :thumbnailUrl, :content, 'DRAFT', :createdAt, null)
            on conflict (slug) do nothing
            """, nativeQuery = true)
    int insertDraft(
            @Param("authorId") Long authorId, @Param("title") String title, @Param("slug") String slug,
            @Param("summary") String summary, @Param("thumbnailUrl") String thumbnailUrl,
            @Param("content") String content, @Param("createdAt") Instant createdAt);
}
