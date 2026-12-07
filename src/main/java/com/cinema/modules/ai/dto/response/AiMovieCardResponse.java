package com.cinema.modules.ai.dto.response;

import com.cinema.modules.movie.dto.response.MovieResponse;
import com.fasterxml.jackson.annotation.JsonIgnore;

public record AiMovieCardResponse(MovieResponse movie) implements AiChatCardResponse {

    @JsonIgnore
    @Override
    public String cardKey() {
        return "movie:" + movie.id();
    }
}
