package com.cinema.modules.community.dto.response;

import com.cinema.modules.community.enums.ReviewReactionType;

public record ReviewReactionResponse(long likeCount, long dislikeCount, ReviewReactionType viewerReaction) {

    public static final ReviewReactionResponse EMPTY = new ReviewReactionResponse(0, 0, null);
}
