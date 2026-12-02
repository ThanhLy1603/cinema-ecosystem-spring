package com.cinema.modules.booking.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.modules.auth.security.AuthenticatedUser;
import com.cinema.modules.booking.dto.request.BookingPointsRequest;
import com.cinema.modules.booking.dto.response.BookingPromotionResponse;
import com.cinema.modules.booking.service.interfaces.IBookingPromotionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bookings/pending/points")
@RequiredArgsConstructor
public class BookingPointsController {

    private final IBookingPromotionService bookingPromotionService;

    @PutMapping
    public ResponseEntity<ApiResponse<BookingPromotionResponse>> applyPoints(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @RequestParam(required = false) Long bookingId,
            @Valid @RequestBody BookingPointsRequest bookingPointsRequest) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã áp dụng điểm thưởng",
                bookingPromotionService.applyPoints(
                        authenticatedUser.userId(), bookingId, bookingPointsRequest.points())));
    }

    @DeleteMapping
    public ResponseEntity<ApiResponse<BookingPromotionResponse>> removePoints(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser, @RequestParam(required = false) Long bookingId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã bỏ đổi điểm", bookingPromotionService.removePoints(authenticatedUser.userId(), bookingId)));
    }
}
