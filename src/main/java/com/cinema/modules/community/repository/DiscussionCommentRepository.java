package com.cinema.modules.community.repository;

import com.cinema.modules.community.enums.DiscussionCommentStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class DiscussionCommentRepository {

    private static final String MODERATION_FILTER = "where post_id = :postId and (:status is null or status = :status)";

    private static final RowMapper<DiscussionCommentRow> COMMENT_MAPPER = (resultSet, rowNumber) -> {
        OffsetDateTime createdAt = resultSet.getObject("created_at", OffsetDateTime.class);
        return new DiscussionCommentRow(resultSet.getLong("id"), resultSet.getLong("root_id"),
                resultSet.getObject("parent_id", Long.class), resultSet.getObject("user_id", Long.class),
                resultSet.getString("content"), DiscussionCommentStatus.valueOf(resultSet.getString("status")),
                resultSet.getInt("depth"), createdAt == null ? null : createdAt.toInstant());
    };

    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    public List<DiscussionCommentRow> findThreads(DiscussionTarget discussionTarget, Long ownerId, int limit, long offset) {
        return namedParameterJdbcTemplate.query("""
                with recursive roots as (
                    select id, parent_id, user_id, content, status, created_at
                    from %1$s where %2$s = :ownerId and parent_id is null
                    order by id desc limit :limit offset :offset
                ), comment_tree as (
                    select roots.*, roots.id as root_id, 0 as depth, array[roots.id] as path from roots
                    union all
                    select child.id, child.parent_id, child.user_id, child.content, child.status, child.created_at,
                           parent.root_id, parent.depth + 1, parent.path || child.id
                    from comment_tree parent
                    join %1$s child on child.%2$s = :ownerId and child.parent_id = parent.id
                )
                select id, root_id, parent_id, depth, status, created_at,
                       case when status = 'ACTIVE' then user_id end as user_id,
                       case when status = 'ACTIVE' then content end as content
                from comment_tree order by root_id desc, path
                """.formatted(discussionTarget.getTableName(), discussionTarget.getOwnerColumn()),
                Map.of("ownerId", ownerId, "limit", limit, "offset", offset), COMMENT_MAPPER);
    }

    public long countThreads(DiscussionTarget discussionTarget, Long ownerId) {
        return namedParameterJdbcTemplate.queryForObject("""
                select count(*) from %s where %s = :ownerId and parent_id is null
                """.formatted(discussionTarget.getTableName(), discussionTarget.getOwnerColumn()), Map.of("ownerId", ownerId), Long.class);
    }

    public boolean lockActiveParent(DiscussionTarget discussionTarget, Long ownerId, Long parentId) {
        return !namedParameterJdbcTemplate.queryForList("""
                select id from %s
                where %s = :ownerId and id = :parentId and status = 'ACTIVE'
                for share
                """.formatted(discussionTarget.getTableName(), discussionTarget.getOwnerColumn()),
                Map.of("ownerId", ownerId, "parentId", parentId), Long.class).isEmpty();
    }

    public Optional<Long> insertIfNew(DiscussionTarget discussionTarget, Long ownerId, Long userId, Long parentId, UUID requestId, String content) {
        return namedParameterJdbcTemplate.queryForList("""
                insert into %s (%s, user_id, parent_id, request_id, content)
                values (:ownerId, :userId, :parentId, :requestId, :content)
                on conflict on constraint %s do nothing returning id
                """.formatted(discussionTarget.getTableName(), discussionTarget.getOwnerColumn(), discussionTarget.getRequestConstraint()),
                commentParameters(ownerId, userId, parentId, requestId, content), Long.class).stream().findFirst();
    }

    public Optional<Long> findMatchingRequest(DiscussionTarget discussionTarget, Long ownerId, Long userId, Long parentId, UUID requestId, String content) {
        return namedParameterJdbcTemplate.queryForList("""
                select id from %s where %s = :ownerId and user_id = :userId and request_id = :requestId
                and parent_id is not distinct from :parentId and content = :content
                """.formatted(discussionTarget.getTableName(), discussionTarget.getOwnerColumn()),
                commentParameters(ownerId, userId, parentId, requestId, content), Long.class).stream().findFirst();
    }

    public List<DiscussionCommentRow> findModerationComments(Long postId, DiscussionCommentStatus status, int limit, long offset) {
        return namedParameterJdbcTemplate.query("""
                select id, id as root_id, parent_id, user_id, content, status, 0 as depth, created_at from blog_comments
                """ + MODERATION_FILTER + " order by id desc limit :limit offset :offset",
                moderationParameters(postId, status).addValue("limit", limit).addValue("offset", offset), COMMENT_MAPPER);
    }

    public long countModerationComments(Long postId, DiscussionCommentStatus status) {
        return namedParameterJdbcTemplate.queryForObject("select count(*) from blog_comments " + MODERATION_FILTER,
                moderationParameters(postId, status), Long.class);
    }

    public boolean updateStatus(Long postId, Long commentId, DiscussionCommentStatus status) {
        return namedParameterJdbcTemplate.update("""
                update blog_comments set status = :status where post_id = :postId and id = :commentId
                """, Map.of("postId", postId, "commentId", commentId, "status", status.name())) == 1;
    }

    private static MapSqlParameterSource moderationParameters(Long postId, DiscussionCommentStatus status) {
        return new MapSqlParameterSource("postId", postId).addValue("status", status == null ? null : status.name(), Types.VARCHAR);
    }

    private static MapSqlParameterSource commentParameters(Long ownerId, Long userId, Long parentId, UUID requestId, String content) {
        return new MapSqlParameterSource("ownerId", ownerId).addValue("userId", userId)
                .addValue("parentId", parentId, Types.BIGINT).addValue("requestId", requestId).addValue("content", content);
    }

    public record DiscussionCommentRow(Long id, Long rootId, Long parentId, Long userId, String content,
                                 DiscussionCommentStatus status, int depth, Instant createdAt) {
    }
}
