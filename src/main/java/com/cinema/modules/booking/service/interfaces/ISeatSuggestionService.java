package com.cinema.modules.booking.service.interfaces;

import com.cinema.modules.booking.dto.response.SeatHoldProposalResponse;
import com.cinema.modules.booking.dto.response.SeatSuggestionResponse;
import com.cinema.modules.booking.enums.SeatZonePreference;

import java.util.List;

public interface ISeatSuggestionService {

    SeatSuggestionResponse suggestSeats(
            Long showtimeId, int quantity, String seatTypeCode, SeatZonePreference seatZonePreference);

    SeatHoldProposalResponse proposeSeatHold(Long showtimeId, List<String> seatLabels);
}
