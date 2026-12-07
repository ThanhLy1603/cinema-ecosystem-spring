package com.cinema.modules.ai.tool;

import com.cinema.common.exception.AppException;
import com.cinema.common.response.PageResponse;
import com.cinema.modules.ai.dto.response.AiMovieCardResponse;
import com.cinema.modules.ai.dto.response.AiShowtimeListCardResponse;
import com.cinema.modules.booking.enums.SeatZonePreference;
import com.cinema.modules.booking.service.interfaces.ISeatSuggestionService;
import com.cinema.modules.cinema.dto.response.CinemaResponse;
import com.cinema.modules.cinema.enums.CinemaStatus;
import com.cinema.modules.cinema.enums.ScreenType;
import com.cinema.modules.cinema.service.interfaces.ICinemaPublicService;
import com.cinema.modules.movie.dto.response.MovieCastResponse;
import com.cinema.modules.movie.dto.response.MovieDetailResponse;
import com.cinema.modules.movie.dto.response.MovieResponse;
import com.cinema.modules.movie.enums.AgeRating;
import com.cinema.modules.movie.enums.CastRoleType;
import com.cinema.modules.movie.enums.MovieStatus;
import com.cinema.modules.movie.service.interfaces.IMoviePublicService;
import com.cinema.modules.showtime.dto.response.PublicMovieShowtimesResponse;
import com.cinema.modules.showtime.dto.response.PublicShowtimeResponse;
import com.cinema.modules.showtime.service.interfaces.IShowtimePublicService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiCinemaToolsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

    @Mock
    private IShowtimePublicService showtimePublicService;

    @Mock
    private ICinemaPublicService cinemaPublicService;

    @Mock
    private IMoviePublicService moviePublicService;

    @Mock
    private ISeatSuggestionService seatSuggestionService;

    private AiCinemaTools aiCinemaTools;
    private AiToolSession aiToolSession;
    private ToolContext toolContext;

    @BeforeEach
    void setUp() {
        aiCinemaTools = new AiCinemaTools(showtimePublicService, cinemaPublicService, moviePublicService,
                seatSuggestionService, Clock.fixed(Instant.parse("2026-12-07T02:00:00Z"), ZoneOffset.UTC));
        aiToolSession = new AiToolSession();
        toolContext = new ToolContext(Map.of(AiCinemaTools.SESSION_KEY, aiToolSession));
    }

    @Test
    void searchesShowtimesByCinemaWithoutAccentsAndKeepsOnlyTheEveningOnes() {
        when(cinemaPublicService.findPublicCinemas(null)).thenReturn(List.of(
                cinema(1L, "Star Cineplex Bitexco", "Tầng 3, Bitexco Financial Tower, Q1"),
                cinema(2L, "Star Cineplex Landmark", "Tầng B1, Landmark 81, Bình Thạnh")));
        when(showtimePublicService.findShowtimes(2L, TODAY, null)).thenReturn(List.of(new PublicMovieShowtimesResponse(
                7L, "lat-mat-7", "Lật Mặt 7", null, AgeRating.C13, 120, List.of(
                        showtime(40L, "2026-12-07T07:00:00Z"),
                        showtime(41L, "2026-12-07T12:30:00Z")))));

        String result = aiCinemaTools.searchShowtimes(null, "rạp landmark", null, "17:00", null, toolContext);

        assertTrue(result.contains("showtimeId=41: 19:30, Phòng 1, 2D, giá từ 75.000đ"));
        assertFalse(result.contains("showtimeId=40"));
        AiShowtimeListCardResponse aiShowtimeListCardResponse =
                assertInstanceOf(AiShowtimeListCardResponse.class, aiToolSession.cards().getFirst());
        assertEquals(TODAY, aiShowtimeListCardResponse.date());
        assertEquals(List.of(41L), aiShowtimeListCardResponse.groups().getFirst().showtimes().stream()
                .map(PublicShowtimeResponse::id).toList());
        verify(showtimePublicService, never()).findShowtimes(eq(1L), any(), any());
    }

    @Test
    void namesTheOpenCinemasWhenTheKeywordMatchesNone() {
        when(cinemaPublicService.findPublicCinemas(null))
                .thenReturn(List.of(cinema(1L, "Star Cineplex Bitexco", "Quận 1")));

        String result = aiCinemaTools.searchShowtimes(null, "Đà Nẵng", null, null, null, toolContext);

        assertTrue(result.contains("Các rạp đang mở: Star Cineplex Bitexco"));
        assertTrue(aiToolSession.cards().isEmpty());
        verifyNoInteractions(showtimePublicService);
    }

    @Test
    void refusesDatesInThePastOrWithABadFormat() {
        assertTrue(aiCinemaTools.searchShowtimes(null, null, "2026-12-06", null, null, toolContext)
                .contains("ngày đã qua"));
        assertTrue(aiCinemaTools.searchShowtimes(null, null, "07/12/2026", null, null, toolContext)
                .contains("yyyy-MM-dd"));
        verifyNoInteractions(cinemaPublicService, showtimePublicService);
    }

    @Test
    void movieInfoPrefersTheExactTitleAndAddsAMovieCard() {
        MovieResponse sequelMovieResponse = movie(8L, "Lật Mặt 7: Một Điều Ước", "lat-mat-7-mot-dieu-uoc");
        MovieResponse movieResponse = movie(7L, "Lật Mặt 7", "lat-mat-7");
        when(moviePublicService.searchMovies(isNull(), isNull(), eq(MovieStatus.NOW_SHOWING), isNull(), eq(0), anyInt()))
                .thenReturn(page(List.of(sequelMovieResponse, movieResponse)));
        when(moviePublicService.searchMovies(isNull(), isNull(), eq(MovieStatus.COMING_SOON), isNull(), eq(0), anyInt()))
                .thenReturn(page(List.of()));
        when(moviePublicService.searchMovies(isNull(), isNull(), eq(MovieStatus.ENDED), isNull(), eq(0), anyInt()))
                .thenReturn(page(List.of()));
        when(moviePublicService.getMovieBySlug("lat-mat-7")).thenReturn(new MovieDetailResponse(7L, "Lật Mặt 7",
                "lat-mat-7", null, 138, LocalDate.of(2026, 11, 20), null, AgeRating.C13, null, null, null,
                "Câu chuyện gia đình.", MovieStatus.NOW_SHOWING, List.of(),
                List.of(new MovieCastResponse(1L, "Lý Hải", null, CastRoleType.DIRECTOR, null)), false));

        String result = aiCinemaTools.getMovieInfo("lat mat 7", toolContext);

        assertTrue(result.startsWith("Phim: Lật Mặt 7.\n"));
        assertTrue(result.contains("Đạo diễn: Lý Hải."));
        assertTrue(result.contains("Phim khác cũng khớp từ khóa: Lật Mặt 7: Một Điều Ước."));
        assertEquals(7L, assertInstanceOf(AiMovieCardResponse.class, aiToolSession.cards().getFirst()).movie().id());
    }

    @Test
    void seatSuggestionErrorsAreReportedToTheModelWithoutACard() {
        when(seatSuggestionService.suggestSeats(41L, 2, null, SeatZonePreference.CENTER))
                .thenThrow(new AppException("Đã hết thời gian đặt vé cho suất chiếu này", HttpStatus.CONFLICT,
                        "SHOWTIME_STARTED"));

        String result = aiCinemaTools.suggestSeats(41L, 2, null, "giữa", toolContext);

        assertEquals("Không gợi ý được ghế: Đã hết thời gian đặt vé cho suất chiếu này.", result);
        assertTrue(aiToolSession.cards().isEmpty());
    }

    private static CinemaResponse cinema(Long cinemaId, String name, String address) {
        return new CinemaResponse(cinemaId, name, name.toLowerCase().replace(' ', '-'), "Hồ Chí Minh", address, null,
                null, null, CinemaStatus.ACTIVE, List.of(), 3, false);
    }

    private static PublicShowtimeResponse showtime(Long showtimeId, String startTime) {
        Instant startInstant = Instant.parse(startTime);
        return new PublicShowtimeResponse(showtimeId, 3L, "Phòng 1", ScreenType.SCREEN_2D, startInstant,
                startInstant.plusSeconds(7200), BigDecimal.valueOf(75000));
    }

    private static MovieResponse movie(Long movieId, String title, String slug) {
        return new MovieResponse(movieId, title, slug, null, 120, LocalDate.of(2026, 11, 20), null, AgeRating.C13,
                null, null, null, MovieStatus.NOW_SHOWING, List.of(), false);
    }

    private static PageResponse<MovieResponse> page(List<MovieResponse> movieResponses) {
        return new PageResponse<>(movieResponses, 0, 100, movieResponses.size(), 1);
    }
}
