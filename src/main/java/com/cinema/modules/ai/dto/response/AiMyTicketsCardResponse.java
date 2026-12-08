package com.cinema.modules.ai.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.List;

public record AiMyTicketsCardResponse(List<AiTicketSummaryResponse> bookings, AiTicketSummaryResponse pendingBooking)
        implements AiChatCardResponse {

    @JsonIgnore
    @Override
    public String cardKey() {
        return "my-tickets";
    }
}
