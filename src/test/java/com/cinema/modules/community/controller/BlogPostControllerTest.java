package com.cinema.modules.community.controller;

import com.cinema.common.exception.GlobalExceptionHandler;
import com.cinema.common.response.PageResponse;
import com.cinema.config.security.SecurityConfig;
import com.cinema.modules.auth.security.AuthenticatedUser;
import com.cinema.modules.auth.security.JwtAuthenticationFilter;
import com.cinema.modules.auth.security.JwtTokenProvider;
import com.cinema.modules.auth.security.RestSecurityErrorHandler;
import com.cinema.modules.community.service.interfaces.IBlogPostService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({PublicBlogPostController.class, AdminBlogPostController.class})
@ContextConfiguration(classes = {PublicBlogPostController.class, AdminBlogPostController.class, SecurityConfig.class,
        GlobalExceptionHandler.class, JwtAuthenticationFilter.class, RestSecurityErrorHandler.class})
class BlogPostControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IBlogPostService blogPostService;

    @MockBean
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void guestsCanReadThePublishedList() throws Exception {
        when(blogPostService.findPublishedPosts(0, 12)).thenReturn(new PageResponse<>(List.of(), 0, 12, 0, 0));

        mockMvc.perform(get("/api/v1/community/blog"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void managerCannotReadOrSubmitDrafts() throws Exception {
        when(jwtTokenProvider.parseAccessToken("manager"))
                .thenReturn(Optional.of(new AuthenticatedUser(7L, "manager@example.test", List.of("ROLE_MANAGER"))));

        mockMvc.perform(get("/api/v1/admin/community/blog/1").header("Authorization", "Bearer manager"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/community/blog").header("Authorization", "Bearer manager")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(blogPostService);
    }
}
