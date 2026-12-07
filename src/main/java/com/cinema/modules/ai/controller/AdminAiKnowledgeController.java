package com.cinema.modules.ai.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.modules.ai.dto.request.KnowledgeArticleRequest;
import com.cinema.modules.ai.dto.response.AdminAiStatusResponse;
import com.cinema.modules.ai.dto.response.AdminKnowledgeArticleResponse;
import com.cinema.modules.ai.dto.response.KnowledgeMatchResponse;
import com.cinema.modules.ai.dto.response.KnowledgeReindexResponse;
import com.cinema.modules.ai.enums.KnowledgeIndexState;
import com.cinema.modules.ai.service.interfaces.IKnowledgeArticleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/ai/knowledge")
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
@RequiredArgsConstructor
public class AdminAiKnowledgeController {

    private final IKnowledgeArticleService knowledgeArticleService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<AdminKnowledgeArticleResponse>>> findArticles() {
        return ResponseEntity.ok(ApiResponse.success(knowledgeArticleService.findArticles()));
    }

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<AdminAiStatusResponse>> getStatus() {
        return ResponseEntity.ok(ApiResponse.success(knowledgeArticleService.getStatus()));
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<List<KnowledgeMatchResponse>>> previewSearch(@RequestParam String query) {
        return ResponseEntity.ok(ApiResponse.success(knowledgeArticleService.previewSearch(query)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AdminKnowledgeArticleResponse>> createArticle(
            @Valid @RequestBody KnowledgeArticleRequest knowledgeArticleRequest) {
        AdminKnowledgeArticleResponse adminKnowledgeArticleResponse =
                knowledgeArticleService.createArticle(knowledgeArticleRequest);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(savedMessage(adminKnowledgeArticleResponse), adminKnowledgeArticleResponse));
    }

    @PutMapping("/{articleId}")
    public ResponseEntity<ApiResponse<AdminKnowledgeArticleResponse>> updateArticle(
            @PathVariable Long articleId, @Valid @RequestBody KnowledgeArticleRequest knowledgeArticleRequest) {
        AdminKnowledgeArticleResponse adminKnowledgeArticleResponse =
                knowledgeArticleService.updateArticle(articleId, knowledgeArticleRequest);
        return ResponseEntity.ok(
                ApiResponse.success(savedMessage(adminKnowledgeArticleResponse), adminKnowledgeArticleResponse));
    }

    @DeleteMapping("/{articleId}")
    public ResponseEntity<ApiResponse<Void>> deleteArticle(@PathVariable Long articleId) {
        knowledgeArticleService.deleteArticle(articleId);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa bài tri thức", null));
    }

    @PostMapping("/reindex")
    public ResponseEntity<ApiResponse<KnowledgeReindexResponse>> reindexPendingArticles() {
        return ResponseEntity.ok(ApiResponse.success(knowledgeArticleService.reindexPendingArticles()));
    }

    private static String savedMessage(AdminKnowledgeArticleResponse adminKnowledgeArticleResponse) {
        return adminKnowledgeArticleResponse.indexState() == KnowledgeIndexState.INDEXED
                ? "Đã lưu bài tri thức"
                : "Đã lưu bài tri thức, chưa tạo được vector tìm kiếm";
    }
}
