package com.cinema.modules.showtime.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ShowtimeBulkCreateRequest(
        @NotEmpty(message = "Vui lòng thêm ít nhất một suất chiếu")
        @Size(max = 200, message = "Tối đa 200 suất chiếu mỗi lượt")
        List<@NotNull(message = "Suất chiếu không hợp lệ") @Valid ShowtimeRequest> items,

        boolean dryRun) {
}
