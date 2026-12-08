package com.cinema.modules.ai.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.modules.ai.dto.response.AiChatMessageResponse;
import com.cinema.modules.ai.dto.response.AiChatSessionResponse;
import com.cinema.modules.ai.service.interfaces.IAiChatHistoryService;
import com.cinema.modules.auth.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/ai/sessions")
@RequiredArgsConstructor
public class AiChatSessionController {

    private final IAiChatHistoryService aiChatHistoryService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<AiChatSessionResponse>>> listSessions(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return ResponseEntity.ok(ApiResponse.success(aiChatHistoryService.listSessions(authenticatedUser.userId())));
    }

    @GetMapping("/{sessionId}/messages")
    public ResponseEntity<ApiResponse<List<AiChatMessageResponse>>> getMessages(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser, @PathVariable Long sessionId) {
        return ResponseEntity.ok(ApiResponse.success(
                aiChatHistoryService.getMessages(authenticatedUser.userId(), sessionId)));
    }

    @DeleteMapping("/{sessionId}")
    public ResponseEntity<ApiResponse<Void>> deleteSession(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser, @PathVariable Long sessionId) {
        aiChatHistoryService.deleteSession(authenticatedUser.userId(), sessionId);
        return ResponseEntity.ok(ApiResponse.success(null));
    }
}
