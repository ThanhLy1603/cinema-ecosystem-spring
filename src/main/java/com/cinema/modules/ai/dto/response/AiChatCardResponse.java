package com.cinema.modules.ai.dto.response;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = AiShowtimeListCardResponse.class, name = "SHOWTIME_LIST"),
        @JsonSubTypes.Type(value = AiMovieCardResponse.class, name = "MOVIE"),
        @JsonSubTypes.Type(value = AiSeatSuggestionCardResponse.class, name = "SEAT_SUGGESTION")
})
public sealed interface AiChatCardResponse
        permits AiShowtimeListCardResponse, AiMovieCardResponse, AiSeatSuggestionCardResponse {

    String cardKey();
}
