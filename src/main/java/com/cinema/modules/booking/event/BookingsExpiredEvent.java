package com.cinema.modules.booking.event;

import java.util.List;

public record BookingsExpiredEvent(List<Long> bookingIds) {
}
