package com.cinema.modules.community.dto.response;

import com.fasterxml.jackson.databind.JsonNode;

public record BlogPostDetailResponse(BlogPostSummaryResponse post, JsonNode content, String authorName) {
}
