package com.cinema.modules.community.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum BlogPostStatus {
    DRAFT,
    PUBLISHED,
    ARCHIVED;

    @JsonCreator
    public static BlogPostStatus fromValue(String status) {
        return valueOf(status);
    }
}
