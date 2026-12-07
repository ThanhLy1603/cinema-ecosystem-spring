package com.cinema.modules.booking.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record SeatSuggestionOptionResponse(List<SuggestedSeatResponse> seats, BigDecimal totalPrice, boolean nearAisle) {
}
