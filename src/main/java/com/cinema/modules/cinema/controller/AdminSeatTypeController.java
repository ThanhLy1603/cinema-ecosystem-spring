package com.cinema.modules.cinema.controller;

import com.cinema.common.response.ApiResponse;
import com.cinema.modules.cinema.dto.request.SeatTypeSurchargeRequest;
import com.cinema.modules.cinema.dto.response.SeatTypeResponse;
import com.cinema.modules.cinema.service.interfaces.ISeatTypeAdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/seat-types")
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
@RequiredArgsConstructor
public class AdminSeatTypeController {

    private final ISeatTypeAdminService seatTypeAdminService;

    @PutMapping("/{seatTypeId}/surcharge")
    public ResponseEntity<ApiResponse<SeatTypeResponse>> updateSurcharge(
            @PathVariable Long seatTypeId, @Valid @RequestBody SeatTypeSurchargeRequest seatTypeSurchargeRequest) {
        return ResponseEntity.ok(ApiResponse.success(
                "Cập nhật phụ thu loại ghế thành công",
                seatTypeAdminService.updateSurcharge(seatTypeId, seatTypeSurchargeRequest)));
    }
}
