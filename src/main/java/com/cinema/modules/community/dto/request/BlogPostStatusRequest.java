package com.cinema.modules.community.dto.request;

import com.cinema.modules.community.enums.BlogPostStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record BlogPostStatusRequest(@NotNull @PositiveOrZero Long version, @NotNull BlogPostStatus status) {
}
