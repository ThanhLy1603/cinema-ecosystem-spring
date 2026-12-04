package com.cinema.modules.community.repository.jdbc;

import com.cinema.modules.community.dto.response.ReviewReactionResponse;
import com.cinema.modules.community.enums.ReviewReactionType;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class ReviewReactionRepository {

    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    public Map<Long, ReviewReactionResponse> findSummaries(Collection<Long> reviewIds, Long viewerId) {
        if (reviewIds.isEmpty()) {
            return Map.of();
        }

        return namedParameterJdbcTemplate.query("""
                select review_id,
                       count(*) filter (where reaction_type = 'LIKE') as like_count,
                       count(*) filter (where reaction_type = 'DISLIKE') as dislike_count,
                       max(reaction_type) filter (where user_id = :viewerId) as viewer_reaction
                from review_reactions
                where review_id in (:reviewIds) and reaction_type in ('LIKE', 'DISLIKE')
                group by review_id
                """, new MapSqlParameterSource("reviewIds", reviewIds).addValue("viewerId", viewerId, Types.BIGINT),
                resultSet -> {
                    Map<Long, ReviewReactionResponse> reviewReactionResponses = new HashMap<>();
                    while (resultSet.next()) {
                        String viewerReaction = resultSet.getString("viewer_reaction");
                        reviewReactionResponses.put(resultSet.getLong("review_id"), new ReviewReactionResponse(
                                resultSet.getLong("like_count"),
                                resultSet.getLong("dislike_count"),
                                viewerReaction == null ? null : ReviewReactionType.valueOf(viewerReaction)));
                    }
                    return reviewReactionResponses;
                });
    }

    public void save(Long reviewId, Long userId, ReviewReactionType reviewReactionType) {
        namedParameterJdbcTemplate.update("""
                insert into review_reactions (review_id, user_id, reaction_type)
                values (:reviewId, :userId, :reactionType)
                on conflict on constraint uq_user_review_reaction do update
                set reaction_type = excluded.reaction_type
                """, new MapSqlParameterSource("reviewId", reviewId)
                .addValue("userId", userId)
                .addValue("reactionType", reviewReactionType.name()));
    }

    public void delete(Long reviewId, Long userId) {
        namedParameterJdbcTemplate.update("""
                delete from review_reactions where review_id = :reviewId and user_id = :userId
                """, new MapSqlParameterSource("reviewId", reviewId).addValue("userId", userId));
    }
}
