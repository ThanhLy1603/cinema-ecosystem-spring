package com.cinema.modules.booking.dto.response;

import java.math.BigDecimal;

public record SuggestedSeatResponse(Long id, String row, int number, String type, int span, BigDecimal price) {
}
