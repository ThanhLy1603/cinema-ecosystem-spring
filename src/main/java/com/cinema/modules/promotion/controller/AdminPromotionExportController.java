package com.cinema.modules.promotion.controller;

import com.cinema.common.excel.ImportFiles;
import com.cinema.modules.auth.security.AuthenticatedUser;
import com.cinema.modules.promotion.enums.PromotionState;
import com.cinema.modules.promotion.service.interfaces.IPromotionExportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/promotions")
@PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_MANAGER')")
@RequiredArgsConstructor
public class AdminPromotionExportController {

    private final IPromotionExportService promotionExportService;

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportPromotions(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) PromotionState state) {
        return ImportFiles.toXlsxResponse(
                promotionExportService.exportPromotions(authenticatedUser.userId(), keyword, state),
                "danh-sach-ma-khuyen-mai.xlsx");
    }
}
