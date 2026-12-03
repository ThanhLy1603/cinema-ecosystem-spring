package com.cinema.modules.community.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum ReviewReactionType {
    LIKE,
    DISLIKE;

    @JsonCreator
    public static ReviewReactionType fromValue(String reactionType) {
        return valueOf(reactionType);
    }
}
