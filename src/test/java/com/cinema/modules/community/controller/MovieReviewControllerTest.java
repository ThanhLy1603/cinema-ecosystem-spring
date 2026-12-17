package com.cinema.modules.community.controller;

import com.cinema.common.exception.GlobalExceptionHandler;
import com.cinema.common.response.PageResponse;
import com.cinema.config.security.SecurityConfig;
import com.cinema.modules.auth.security.AuthenticatedUser;
import com.cinema.modules.auth.security.JwtAuthenticationFilter;
import com.cinema.modules.auth.security.JwtTokenProvider;
import com.cinema.modules.auth.security.RestSecurityErrorHandler;
import com.cinema.modules.community.dto.request.MovieReviewRequest;
import com.cinema.modules.community.dto.response.MovieReviewResponse;
import com.cinema.modules.community.dto.response.MovieReviewSummaryResponse;
import com.cinema.modules.community.dto.response.RatingCountResponse;
import com.cinema.modules.community.dto.response.RecentMovieReviewResponse;
import com.cinema.modules.community.dto.response.ReviewReactionResponse;
import com.cinema.modules.community.dto.response.ReviewedMovieResponse;
import com.cinema.modules.community.enums.ReviewSort;
import com.cinema.modules.community.service.interfaces.IMovieRatingService;
import com.cinema.modules.community.service.interfaces.IMovieReviewService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({MovieReviewController.class, RecentMovieReviewController.class})
@ContextConfiguration(classes = {MovieReviewController.class, RecentMovieReviewController.class, SecurityConfig.class, GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class, RestSecurityErrorHandler.class})
class MovieReviewControllerTest {

    private static final String REVIEWS_PATH = "/api/v1/movies/7/reviews";
    private static final String REVIEW_BODY = """
            {"rating": 8, "content": "Phim hay"}
            """;
    private static final MovieReviewResponse REVIEW = new MovieReviewResponse(
            11L, 7L, "Người mua vé", 8, "Phim hay", true, true,
            Instant.parse("2026-12-02T00:00:00Z"), ReviewReactionResponse.EMPTY, 3L);

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IMovieReviewService movieReviewService;

    @MockBean
    private IMovieRatingService movieRatingService;

    @MockBean
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void guestsCanReadPaginatedReviews() throws Exception {
        when(movieReviewService.findReviews(7L, null, ReviewSort.NEWEST, null, 1, 5))
                .thenReturn(new PageResponse<>(List.of(), 1, 5, 5, 1));

        mockMvc.perform(get(REVIEWS_PATH).param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.totalElements").value(5));
    }

    @Test
    void guestsCanReadRecentReviewsWithMovieNavigationData() throws Exception {
        RecentMovieReviewResponse recentMovieReviewResponse = new RecentMovieReviewResponse(
                REVIEW, "Phim A", "phim-a", "/posters/phim-a.jpg");
        when(movieReviewService.findRecentReviews(null, null, ReviewSort.NEWEST, 1, 12))
                .thenReturn(new PageResponse<>(List.of(recentMovieReviewResponse), 1, 12, 13, 2));

        mockMvc.perform(get("/api/v1/movies/public/reviews").param("page", "1").param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].movieSlug").value("phim-a"))
                .andExpect(jsonPath("$.data.content[0].moviePosterUrl").value("/posters/phim-a.jpg"))
                .andExpect(jsonPath("$.data.content[0].review.rating").value(8))
                .andExpect(jsonPath("$.data.content[0].review.commentCount").value(3))
                .andExpect(jsonPath("$.data.totalPages").value(2));
    }

    @Test
    void reviewListsPassSortAndFilters() throws Exception {
        when(movieReviewService.findReviews(7L, null, ReviewSort.HELPFUL, 9, 0, 10))
                .thenReturn(new PageResponse<>(List.of(REVIEW), 0, 10, 1, 1));
        when(movieReviewService.findRecentReviews(7L, null, ReviewSort.HIGHEST, 0, 12))
                .thenReturn(new PageResponse<>(List.of(), 0, 12, 0, 0));

        mockMvc.perform(get(REVIEWS_PATH).param("sort", "HELPFUL").param("rating", "9").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].commentCount").value(3));
        mockMvc.perform(get("/api/v1/movies/public/reviews").param("movieId", "7").param("sort", "HIGHEST")
                        .param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void rejectsUnknownSortValues() throws Exception {
        mockMvc.perform(get(REVIEWS_PATH).param("sort", "RANDOM")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/movies/public/reviews").param("sort", "RANDOM"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(movieReviewService);
    }

    @Test
    void guestsCanReadRatingDistributionAndMostReviewedMovies() throws Exception {
        when(movieRatingService.findReviewSummary(7L)).thenReturn(new MovieReviewSummaryResponse(
                7L, 8.5, 2, 1, List.of(new RatingCountResponse(10, 0), new RatingCountResponse(9, 1))));
        when(movieRatingService.findMostReviewedMovies(3)).thenReturn(List.of(
                new ReviewedMovieResponse(7L, "Phim A", "phim-a", "/posters/phim-a.jpg", 8.5, 2)));

        mockMvc.perform(get(REVIEWS_PATH + "/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.averageRating").value(8.5))
                .andExpect(jsonPath("$.data.verifiedCount").value(1))
                .andExpect(jsonPath("$.data.ratingCounts[1].rating").value(9))
                .andExpect(jsonPath("$.data.ratingCounts[1].count").value(1));
        mockMvc.perform(get("/api/v1/movies/public/reviews/top-movies").param("limit", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].slug").value("phim-a"))
                .andExpect(jsonPath("$.data[0].reviewCount").value(2));
    }

    @Test
    void ownReviewUsesOnlyAuthenticatedAccount() throws Exception {
        when(jwtTokenProvider.parseAccessToken("token"))
                .thenReturn(Optional.of(new AuthenticatedUser(3L, "buyer@example.test", List.of("ROLE_CUSTOMER"))));
        when(movieReviewService.findOwnReview(7L, 3L)).thenReturn(Optional.of(REVIEW));

        mockMvc.perform(get(REVIEWS_PATH + "/me")).andExpect(status().isUnauthorized());
        verifyNoInteractions(movieReviewService);
        mockMvc.perform(get(REVIEWS_PATH + "/me").header("Authorization", "Bearer token").param("userId", "99"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.id").value(11));
    }

    @Test
    void everyWriteRequiresAuthentication() throws Exception {
        mockMvc.perform(post(REVIEWS_PATH).contentType(MediaType.APPLICATION_JSON).content(REVIEW_BODY))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put(REVIEWS_PATH + "/11").contentType(MediaType.APPLICATION_JSON).content(REVIEW_BODY))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put(REVIEWS_PATH + "/11/reaction").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reactionType\":\"LIKE\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(REVIEWS_PATH + "/11/reaction"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(movieReviewService);
    }

    @Test
    void sendingReviewUsesAuthenticatedAccount() throws Exception {
        when(jwtTokenProvider.parseAccessToken("token"))
                .thenReturn(Optional.of(new AuthenticatedUser(3L, "buyer@example.test", List.of("ROLE_CUSTOMER"))));
        when(movieReviewService.createReview(7L, 3L, new MovieReviewRequest(BigDecimal.valueOf(8), "Phim hay")))
                .thenReturn(REVIEW);

        mockMvc.perform(post(REVIEWS_PATH).cookie(new Cookie("access_token", "token"))
                        .header("X-Requested-With", "XMLHttpRequest")
                        .contentType(MediaType.APPLICATION_JSON).content(REVIEW_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.verifiedBuyer").value(true))
                .andExpect(jsonPath("$.data.authorName").value("Người mua vé"))
                .andExpect(jsonPath("$.data.reactions.likeCount").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "11", "9.5"})
    void rejectsOutOfRangeOrFractionalRatings(String rating) throws Exception {
        when(jwtTokenProvider.parseAccessToken("token"))
                .thenReturn(Optional.of(new AuthenticatedUser(3L, "buyer@example.test", List.of("ROLE_CUSTOMER"))));

        mockMvc.perform(post(REVIEWS_PATH).header("Authorization", "Bearer token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":" + rating + ",\"content\":\"Phim hay\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.rating").exists());
        verifyNoInteractions(movieReviewService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "\"LOVE\""})
    void rejectsUnknownReactionValues(String reactionType) throws Exception {
        when(jwtTokenProvider.parseAccessToken("token"))
                .thenReturn(Optional.of(new AuthenticatedUser(3L, "viewer@example.test", List.of("ROLE_CUSTOMER"))));

        mockMvc.perform(put(REVIEWS_PATH + "/11/reaction").header("Authorization", "Bearer token")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reactionType\":" + reactionType + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST_BODY"));
        verifyNoInteractions(movieReviewService);
    }
}
