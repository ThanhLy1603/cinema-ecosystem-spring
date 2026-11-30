package com.cinema.modules.promotion.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.modules.promotion.dto.request.PromotionRequest;
import com.cinema.modules.promotion.dto.request.PromotionThumbnailRequest;
import com.cinema.modules.promotion.dto.response.AdminPromotionResponse;
import com.cinema.modules.promotion.enums.PromotionStatus;
import com.cinema.modules.promotion.service.interfaces.IPromotionAdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/promotions")
@PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_MANAGER')")
@RequiredArgsConstructor
public class AdminPromotionController {

    private final IPromotionAdminService promotionAdminService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<AdminPromotionResponse>>> listPromotions() {
        return ResponseEntity.ok(ApiResponse.success(promotionAdminService.listPromotions()));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ApiResponse<AdminPromotionResponse>> createPromotion(
            @Valid @RequestBody PromotionRequest promotionRequest) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Tạo mã giảm giá thành công", promotionAdminService.createPromotion(promotionRequest)));
    }

    @PutMapping("/{promotionId}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ApiResponse<AdminPromotionResponse>> updatePromotion(
            @PathVariable Long promotionId, @Valid @RequestBody PromotionRequest promotionRequest) {
        return ResponseEntity.ok(ApiResponse.success(
                "Cập nhật mã giảm giá thành công",
                promotionAdminService.updatePromotion(promotionId, promotionRequest)));
    }

    @PutMapping("/{promotionId}/thumbnail")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ApiResponse<AdminPromotionResponse>> updateThumbnail(
            @PathVariable Long promotionId,
            @Valid @RequestBody PromotionThumbnailRequest promotionThumbnailRequest) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã cập nhật ảnh đại diện",
                promotionAdminService.updateThumbnail(promotionId, promotionThumbnailRequest.thumbnailUrl())));
    }

    @PostMapping("/{promotionId}/activate")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ApiResponse<AdminPromotionResponse>> activatePromotion(@PathVariable Long promotionId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã bật mã giảm giá", promotionAdminService.changeStatus(promotionId, PromotionStatus.ACTIVE)));
    }

    @PostMapping("/{promotionId}/deactivate")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ApiResponse<AdminPromotionResponse>> deactivatePromotion(@PathVariable Long promotionId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã tắt mã giảm giá", promotionAdminService.changeStatus(promotionId, PromotionStatus.INACTIVE)));
    }
}
