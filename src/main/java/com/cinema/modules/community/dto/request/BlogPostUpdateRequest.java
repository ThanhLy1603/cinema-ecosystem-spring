package com.cinema.modules.community.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record BlogPostUpdateRequest(@NotNull @PositiveOrZero Long version, @NotNull @Valid BlogPostRequest post) {
}
