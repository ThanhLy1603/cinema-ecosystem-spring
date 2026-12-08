package com.cinema.modules.ai.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.modules.ai.dto.request.AiChatRequest;
import com.cinema.modules.ai.dto.response.AiChatReplyResponse;
import com.cinema.modules.ai.dto.response.AiStatusResponse;
import com.cinema.modules.ai.service.interfaces.IAiChatService;
import com.cinema.modules.auth.security.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiChatController {

    private final IAiChatService aiChatService;

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<AiStatusResponse>> getStatus() {
        return ResponseEntity.ok(ApiResponse.success(aiChatService.getStatus()));
    }

    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<AiChatReplyResponse>> chat(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Valid @RequestBody AiChatRequest aiChatRequest,
            HttpServletRequest httpServletRequest) {
        String clientKey = authenticatedUser != null
                ? "user:" + authenticatedUser.userId()
                : "ip:" + httpServletRequest.getRemoteAddr();
        Long userId = authenticatedUser == null ? null : authenticatedUser.userId();
        return ResponseEntity.ok(ApiResponse.success(aiChatService.chat(clientKey, userId, aiChatRequest)));
    }
}
