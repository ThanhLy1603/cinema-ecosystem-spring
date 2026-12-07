package com.cinema.modules.booking.model;

import com.cinema.modules.booking.dto.response.ShowtimeSeatResponse;

import java.util.List;

public record SeatBlock(List<ShowtimeSeatResponse> seats, boolean nearAisle, double score) {
}
