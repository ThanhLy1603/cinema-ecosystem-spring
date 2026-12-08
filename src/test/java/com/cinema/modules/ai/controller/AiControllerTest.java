package com.cinema.modules.ai.controller;

import com.cinema.common.exception.GlobalExceptionHandler;
import com.cinema.config.security.SecurityConfig;
import com.cinema.modules.ai.dto.request.AiChatRequest;
import com.cinema.modules.ai.dto.response.AiChatReplyResponse;
import com.cinema.modules.ai.dto.response.AiMovieCardResponse;
import com.cinema.modules.movie.dto.response.MovieResponse;
import com.cinema.modules.movie.enums.AgeRating;
import com.cinema.modules.movie.enums.MovieStatus;
import com.cinema.modules.ai.dto.response.AiStatusResponse;
import com.cinema.modules.ai.service.interfaces.IAiChatHistoryService;
import com.cinema.modules.ai.service.interfaces.IAiChatService;
import com.cinema.modules.ai.dto.response.AiChatSessionResponse;
import com.cinema.modules.ai.service.interfaces.IKnowledgeArticleService;
import com.cinema.modules.auth.security.AuthenticatedUser;
import com.cinema.modules.auth.security.JwtAuthenticationFilter;
import com.cinema.modules.auth.security.JwtTokenProvider;
import com.cinema.modules.auth.security.RestSecurityErrorHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AiChatController.class, AiChatSessionController.class, AdminAiKnowledgeController.class})
@ContextConfiguration(classes = {AiChatController.class, AiChatSessionController.class, AdminAiKnowledgeController.class,
        SecurityConfig.class,
        GlobalExceptionHandler.class, JwtAuthenticationFilter.class, RestSecurityErrorHandler.class})
class AiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IAiChatService aiChatService;

    @MockBean
    private IAiChatHistoryService aiChatHistoryService;

    @MockBean
    private IKnowledgeArticleService knowledgeArticleService;

    @MockBean
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void guestsCanReadTheStatusAndChat() throws Exception {
        when(aiChatService.getStatus()).thenReturn(new AiStatusResponse(true, "CinemaSphere"));
        MovieResponse movieResponse = new MovieResponse(7L, "Lật Mặt 7", "lat-mat-7", null, 120,
                LocalDate.of(2026, 11, 20), null, AgeRating.C13, null, null, null, MovieStatus.NOW_SHOWING, List.of(),
                false);
        when(aiChatService.chat(eq("ip:127.0.0.1"), isNull(), any(AiChatRequest.class)))
                .thenReturn(new AiChatReplyResponse("Chào bạn", List.of(), List.of(new AiMovieCardResponse(movieResponse)), null));

        mockMvc.perform(get("/api/v1/ai/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(true));
        mockMvc.perform(post("/api/v1/ai/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Xin chào\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reply").value("Chào bạn"))
                .andExpect(jsonPath("$.data.cards[0].type").value("MOVIE"))
                .andExpect(jsonPath("$.data.cards[0].movie.slug").value("lat-mat-7"))
                .andExpect(jsonPath("$.data.cards[0].cardKey").doesNotExist());
    }

    @Test
    void signedInCustomersAreRateLimitedByAccount() throws Exception {
        when(jwtTokenProvider.parseAccessToken("customer"))
                .thenReturn(Optional.of(new AuthenticatedUser(9L, "customer@example.test", List.of("ROLE_CUSTOMER"))));
        when(aiChatService.chat(eq("user:9"), eq(9L), any(AiChatRequest.class)))
                .thenReturn(new AiChatReplyResponse("Chào bạn", List.of(), List.of(), 31L));

        mockMvc.perform(post("/api/v1/ai/chat").header("Authorization", "Bearer customer")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"Xin chào\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sessionId").value(31));
    }

    @Test
    void rejectsBlankAndOversizedQuestions() throws Exception {
        mockMvc.perform(post("/api/v1/ai/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        mockMvc.perform(post("/api/v1/ai/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"" + "a".repeat(1001) + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(aiChatService);
    }

    @Test
    void onlyAdminsManageTheKnowledgeBase() throws Exception {
        when(jwtTokenProvider.parseAccessToken("manager"))
                .thenReturn(Optional.of(new AuthenticatedUser(7L, "manager@example.test", List.of("ROLE_MANAGER"))));

        mockMvc.perform(get("/api/v1/admin/ai/knowledge"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/ai/knowledge").header("Authorization", "Bearer manager"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/ai/knowledge/reindex").header("Authorization", "Bearer manager"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(knowledgeArticleService);
    }

    @Test
    void chatHistoryBelongsToTheSignedInAccount() throws Exception {
        when(jwtTokenProvider.parseAccessToken("customer"))
                .thenReturn(Optional.of(new AuthenticatedUser(9L, "customer@example.test", List.of("ROLE_CUSTOMER"))));
        when(aiChatHistoryService.listSessions(9L)).thenReturn(List.of(new AiChatSessionResponse(31L,
                "Tối nay có phim gì?", Instant.parse("2026-12-07T10:00:00Z"), Instant.parse("2026-12-07T10:05:00Z"))));

        mockMvc.perform(get("/api/v1/ai/sessions"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/ai/sessions").header("Authorization", "Bearer customer"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("Tối nay có phim gì?"));
        mockMvc.perform(delete("/api/v1/ai/sessions/31").header("Authorization", "Bearer customer")
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isOk());
        verify(aiChatHistoryService).deleteSession(9L, 31L);
    }
}
