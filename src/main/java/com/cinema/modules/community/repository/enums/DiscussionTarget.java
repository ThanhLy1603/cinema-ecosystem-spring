package com.cinema.modules.community.repository.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum DiscussionTarget {
    BLOG_POST("blog_comments", "post_id", "uq_blog_comment_request", "BLOG_COMMENT"),
    MOVIE_REVIEW("movie_review_comments", "review_id", "uq_movie_review_comment_request", "MOVIE_REVIEW_COMMENT");

    private final String tableName;
    private final String ownerColumn;
    private final String requestConstraint;
    private final String errorPrefix;
}
