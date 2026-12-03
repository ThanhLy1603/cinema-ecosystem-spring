package com.cinema.modules.community.dto.response;

import java.util.List;

public record DiscussionCommentThreadResponse(Long rootId, List<DiscussionCommentResponse> comments) {
}
