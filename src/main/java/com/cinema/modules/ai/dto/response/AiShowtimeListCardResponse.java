package com.cinema.modules.ai.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

public record AiShowtimeListCardResponse(LocalDate date, List<AiShowtimeGroupResponse> groups)
        implements AiChatCardResponse {

    @JsonIgnore
    @Override
    public String cardKey() {
        return "showtimes:" + date + ":" + groups.stream()
                .flatMap(aiShowtimeGroupResponse -> aiShowtimeGroupResponse.showtimes().stream())
                .map(publicShowtimeResponse -> String.valueOf(publicShowtimeResponse.id()))
                .collect(Collectors.joining(","));
    }
}
