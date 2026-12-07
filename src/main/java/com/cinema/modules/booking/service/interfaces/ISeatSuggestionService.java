package com.cinema.modules.booking.service.interfaces;

import com.cinema.modules.booking.dto.response.SeatSuggestionResponse;
import com.cinema.modules.booking.enums.SeatZonePreference;

public interface ISeatSuggestionService {

    SeatSuggestionResponse suggestSeats(
            Long showtimeId, int quantity, String seatTypeCode, SeatZonePreference seatZonePreference);
}
