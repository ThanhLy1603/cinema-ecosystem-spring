package com.cinema.modules.cinema.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.audit.enums.AuditAction;
import com.cinema.modules.audit.service.PriceChangeAuditor;
import com.cinema.modules.cinema.dto.request.SeatTypeSurchargeRequest;
import com.cinema.modules.cinema.dto.response.SeatTypeResponse;
import com.cinema.modules.cinema.entity.SeatType;
import com.cinema.modules.cinema.repository.SeatTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SeatTypeAdminServiceTest {

    private static final Long SEAT_TYPE_ID = 2L;

    @Mock
    private SeatTypeRepository seatTypeRepository;

    @Mock
    private PublicCinemaCache publicCinemaCache;

    @Mock
    private PriceChangeAuditor priceChangeAuditor;

    private SeatTypeAdminService seatTypeAdminService;

    @BeforeEach
    void setUp() {
        seatTypeAdminService = new SeatTypeAdminService(seatTypeRepository, publicCinemaCache, priceChangeAuditor);
    }

    @Test
    void updateSurchargeSavesTheNewAmountEvictsTheSeatLayoutCacheAndRecordsTheChange() {
        SeatType seatType = new SeatType();
        seatType.setId(SEAT_TYPE_ID);
        seatType.setCode("VIP");
        seatType.setName("Ghế VIP");
        seatType.setDefaultSurcharge(new BigDecimal("15000"));
        when(seatTypeRepository.findById(SEAT_TYPE_ID)).thenReturn(Optional.of(seatType));
        when(seatTypeRepository.saveAndFlush(seatType)).thenReturn(seatType);

        SeatTypeResponse seatTypeResponse = seatTypeAdminService.updateSurcharge(
                SEAT_TYPE_ID, new SeatTypeSurchargeRequest(new BigDecimal("20000")));

        assertEquals(new BigDecimal("20000"), seatTypeResponse.defaultSurcharge());
        verify(publicCinemaCache).evictAfterCommit();
        verify(priceChangeAuditor).recordPriceChange(
                AuditAction.SEAT_SURCHARGE_CHANGED, null, "SEAT_TYPE", SEAT_TYPE_ID, "Ghế VIP",
                new BigDecimal("15000"), new BigDecimal("20000"));
    }

    @Test
    void updateSurchargeOfUnknownSeatTypeIsNotFound() {
        when(seatTypeRepository.findById(SEAT_TYPE_ID)).thenReturn(Optional.empty());

        AppException appException = assertThrows(AppException.class, () -> seatTypeAdminService.updateSurcharge(
                SEAT_TYPE_ID, new SeatTypeSurchargeRequest(BigDecimal.ZERO)));

        assertEquals("SEAT_TYPE_NOT_FOUND", appException.getErrorCode());
        verifyNoInteractions(publicCinemaCache, priceChangeAuditor);
    }
}
