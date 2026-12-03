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
import com.cinema.modules.community.dto.response.RecentMovieReviewResponse;
import com.cinema.modules.community.dto.response.ReviewReactionResponse;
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
            Instant.parse("2026-12-02T00:00:00Z"), ReviewReactionResponse.EMPTY);

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IMovieReviewService movieReviewService;

    @MockBean
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void guestsCanReadPaginatedReviews() throws Exception {
        when(movieReviewService.findReviews(7L, null, 1, 5))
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
        when(movieReviewService.findRecentReviews(1, 12))
                .thenReturn(new PageResponse<>(List.of(recentMovieReviewResponse), 1, 12, 13, 2));

        mockMvc.perform(get("/api/v1/movies/public/reviews").param("page", "1").param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].movieSlug").value("phim-a"))
                .andExpect(jsonPath("$.data.content[0].moviePosterUrl").value("/posters/phim-a.jpg"))
                .andExpect(jsonPath("$.data.content[0].review.rating").value(8))
                .andExpect(jsonPath("$.data.totalPages").value(2));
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
