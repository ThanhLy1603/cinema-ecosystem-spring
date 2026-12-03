package com.cinema.modules.community.controller;

import com.cinema.common.exception.GlobalExceptionHandler;
import com.cinema.common.response.PageResponse;
import com.cinema.config.security.SecurityConfig;
import com.cinema.modules.auth.security.AuthenticatedUser;
import com.cinema.modules.auth.security.JwtAuthenticationFilter;
import com.cinema.modules.auth.security.JwtTokenProvider;
import com.cinema.modules.auth.security.RestSecurityErrorHandler;
import com.cinema.modules.community.dto.request.DiscussionCommentRequest;
import com.cinema.modules.community.dto.response.DiscussionCommentResponse;
import com.cinema.modules.community.dto.response.DiscussionCommentThreadResponse;
import com.cinema.modules.community.service.interfaces.IDiscussionCommentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({BlogCommentController.class, AdminBlogCommentController.class, MovieReviewCommentController.class})
@ContextConfiguration(classes = {BlogCommentController.class, AdminBlogCommentController.class, MovieReviewCommentController.class, SecurityConfig.class,
        GlobalExceptionHandler.class, JwtAuthenticationFilter.class, RestSecurityErrorHandler.class})
class DiscussionCommentControllerTest {

    private static final String COMMENTS_PATH = "/api/v1/community/blog/phim-hay/comments";
    private static final String REVIEW_COMMENTS_PATH = "/api/v1/movies/6/reviews/4/comments";
    private static final String COMMENT_BODY = """
            {"requestId":"6234b8bf-ecc3-461e-9447-5aa8fcff79ea","content":"Bình luận thử","parentId":2}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IDiscussionCommentService discussionCommentService;

    @MockBean
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void publicThreadKeepsRepliesBelowHiddenParent() throws Exception {
        DiscussionCommentThreadResponse blogCommentThreadResponse = new DiscussionCommentThreadResponse(2L, List.of(
                new DiscussionCommentResponse(2L, null, 0, null, null, true, null),
                new DiscussionCommentResponse(3L, 2L, 1, "Khán giả", "Phản hồi", false, null)));
        when(discussionCommentService.findThreads("phim-hay", 0, 8)).thenReturn(
                new PageResponse<>(List.of(blogCommentThreadResponse), 0, 8, 1, 1));

        mockMvc.perform(get(COMMENTS_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].comments[0].hidden").value(true))
                .andExpect(jsonPath("$.data.content[0].comments[0].content").doesNotExist())
                .andExpect(jsonPath("$.data.content[0].comments[1].parentId").value(2));
    }

    @Test
    void commentRequiresLoginAndModerationRequiresAdmin() throws Exception {
        when(jwtTokenProvider.parseAccessToken("manager"))
                .thenReturn(Optional.of(new AuthenticatedUser(7L, "manager@example.test", List.of("ROLE_MANAGER"))));

        mockMvc.perform(post(COMMENTS_PATH).contentType(MediaType.APPLICATION_JSON).content(COMMENT_BODY))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/community/blog/1/comments").header("Authorization", "Bearer manager"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/admin/community/blog/1/comments/2/status").header("Authorization", "Bearer manager")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"HIDDEN\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(discussionCommentService);
    }

    @Test
    void replyUsesAuthenticatedAuthorAndRequestId() throws Exception {
        when(jwtTokenProvider.parseAccessToken("customer"))
                .thenReturn(Optional.of(new AuthenticatedUser(9L, "reader@example.test", List.of("ROLE_CUSTOMER"))));
        DiscussionCommentRequest blogCommentRequest = new DiscussionCommentRequest(
                UUID.fromString("6234b8bf-ecc3-461e-9447-5aa8fcff79ea"), 2L, "Bình luận thử");
        when(discussionCommentService.addComment("phim-hay", 9L, blogCommentRequest)).thenReturn(3L);

        mockMvc.perform(post(COMMENTS_PATH).header("Authorization", "Bearer customer")
                        .contentType(MediaType.APPLICATION_JSON).content(COMMENT_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data").value(3));
    }

    @Test
    void guestsCanReadReviewThreadsButCannotReply() throws Exception {
        when(discussionCommentService.findReviewThreads(6L, 4L, 0, 8)).thenReturn(new PageResponse<>(List.of(), 0, 8, 0, 0));
        mockMvc.perform(get(REVIEW_COMMENTS_PATH)).andExpect(status().isOk());
        mockMvc.perform(post(REVIEW_COMMENTS_PATH).contentType(MediaType.APPLICATION_JSON).content(COMMENT_BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void replyToReviewUsesBothMovieAndReviewIdsWithAuthenticatedAuthor() throws Exception {
        when(jwtTokenProvider.parseAccessToken("customer"))
                .thenReturn(Optional.of(new AuthenticatedUser(9L, "reader@example.test", List.of("ROLE_CUSTOMER"))));
        DiscussionCommentRequest discussionCommentRequest = new DiscussionCommentRequest(
                UUID.fromString("6234b8bf-ecc3-461e-9447-5aa8fcff79ea"), 2L, "Bình luận thử");
        when(discussionCommentService.addReviewComment(6L, 4L, 9L, discussionCommentRequest)).thenReturn(3L);

        mockMvc.perform(post(REVIEW_COMMENTS_PATH).header("Authorization", "Bearer customer")
                        .contentType(MediaType.APPLICATION_JSON).content(COMMENT_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data").value(3));
    }
}
