package com.cinema.modules.ai.dto.response;

import com.cinema.modules.booking.dto.response.SeatHoldProposalResponse;
import com.cinema.modules.booking.dto.response.SuggestedSeatResponse;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.stream.Collectors;

public record AiSeatHoldProposalCardResponse(SeatHoldProposalResponse proposal) implements AiChatCardResponse {

    @JsonIgnore
    @Override
    public String cardKey() {
        return "hold:" + proposal.showtimeId() + ":" + proposal.seats().stream()
                .map(SuggestedSeatResponse::id)
                .map(String::valueOf)
                .collect(Collectors.joining(","));
    }
}
