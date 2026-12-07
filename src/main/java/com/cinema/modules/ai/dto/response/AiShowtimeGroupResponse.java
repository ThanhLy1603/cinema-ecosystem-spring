package com.cinema.modules.ai.dto.response;

import com.cinema.modules.movie.enums.AgeRating;
import com.cinema.modules.showtime.dto.response.PublicShowtimeResponse;

import java.util.List;

public record AiShowtimeGroupResponse(
        Long cinemaId,
        String cinemaName,
        String cinemaSlug,
        Long movieId,
        String movieSlug,
        String movieTitle,
        String posterUrl,
        AgeRating rated,
        int durationMinutes,
        List<PublicShowtimeResponse> showtimes) {
}
