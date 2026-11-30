package com.cinema.modules.cinema.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.audit.enums.AuditAction;
import com.cinema.modules.audit.service.PriceChangeAuditor;
import com.cinema.modules.cinema.dto.request.SeatTypeSurchargeRequest;
import com.cinema.modules.cinema.dto.response.SeatTypeResponse;
import com.cinema.modules.cinema.entity.SeatType;
import com.cinema.modules.cinema.repository.SeatTypeRepository;
import com.cinema.modules.cinema.service.interfaces.ISeatTypeAdminService;
import com.cinema.modules.cinema.util.CinemaMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class SeatTypeAdminService implements ISeatTypeAdminService {

    private final SeatTypeRepository seatTypeRepository;
    private final PublicCinemaCache publicCinemaCache;
    private final PriceChangeAuditor priceChangeAuditor;

    @Transactional
    @Override
    public SeatTypeResponse updateSurcharge(Long seatTypeId, SeatTypeSurchargeRequest seatTypeSurchargeRequest) {
        SeatType seatType = seatTypeRepository.findById(seatTypeId).orElseThrow(
                () -> new AppException("Không tìm thấy loại ghế", HttpStatus.NOT_FOUND, "SEAT_TYPE_NOT_FOUND"));
        BigDecimal oldSurcharge = seatType.getDefaultSurcharge();
        seatType.setDefaultSurcharge(seatTypeSurchargeRequest.defaultSurcharge());
        SeatType savedSeatType = seatTypeRepository.saveAndFlush(seatType);
        publicCinemaCache.evictAfterCommit();
        priceChangeAuditor.recordPriceChange(
                AuditAction.SEAT_SURCHARGE_CHANGED,
                null,
                "SEAT_TYPE",
                seatTypeId,
                savedSeatType.getName(),
                oldSurcharge,
                savedSeatType.getDefaultSurcharge());
        return CinemaMapper.toSeatTypeResponse(savedSeatType);
    }
}
