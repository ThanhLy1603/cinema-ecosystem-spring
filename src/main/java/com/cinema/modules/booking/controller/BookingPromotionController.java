package com.cinema.modules.booking.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.modules.auth.security.AuthenticatedUser;
import com.cinema.modules.booking.dto.request.BookingPromotionRequest;
import com.cinema.modules.booking.dto.response.BookingPromotionResponse;
import com.cinema.modules.booking.service.interfaces.IBookingPromotionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bookings/pending/promotion")
@RequiredArgsConstructor
public class BookingPromotionController {

    private final IBookingPromotionService bookingPromotionService;

    @GetMapping
    public ResponseEntity<ApiResponse<BookingPromotionResponse>> getAppliedPromotion(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser, @RequestParam(required = false) Long bookingId) {
        return ResponseEntity.ok(
                ApiResponse.success(bookingPromotionService.getAppliedPromotion(authenticatedUser.userId(), bookingId)));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<BookingPromotionResponse>> applyPromotion(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @RequestParam(required = false) Long bookingId,
            @Valid @RequestBody BookingPromotionRequest bookingPromotionRequest) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã xét mã giảm giá",
                bookingPromotionService.applyPromotion(
                        authenticatedUser.userId(), bookingId, bookingPromotionRequest.code())));
    }

    @DeleteMapping
    public ResponseEntity<ApiResponse<BookingPromotionResponse>> removePromotion(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser, @RequestParam(required = false) Long bookingId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã gỡ mã giảm giá", bookingPromotionService.removePromotion(authenticatedUser.userId(), bookingId)));
    }
}
