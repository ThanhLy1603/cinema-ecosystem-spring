package com.cinema.modules.ai.dto.response;

import com.cinema.modules.booking.dto.response.SeatSuggestionResponse;
import com.fasterxml.jackson.annotation.JsonIgnore;

public record AiSeatSuggestionCardResponse(SeatSuggestionResponse suggestion) implements AiChatCardResponse {

    @JsonIgnore
    @Override
    public String cardKey() {
        return "seats:" + suggestion.showtimeId() + ":" + suggestion.quantity() + ":" + suggestion.seatTypeCode()
                + ":" + suggestion.preference();
    }
}
