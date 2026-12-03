package com.cinema.modules.community.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum DiscussionCommentStatus {
    ACTIVE,
    HIDDEN;

    @JsonCreator
    public static DiscussionCommentStatus fromValue(String status) {
        return valueOf(status);
    }
}
