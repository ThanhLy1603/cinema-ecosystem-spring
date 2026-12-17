package com.cinema.modules.booking.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.booking.dto.response.SeatHoldProposalResponse;
import com.cinema.modules.booking.dto.response.SeatSuggestionResponse;
import com.cinema.modules.booking.dto.response.SuggestedSeatResponse;
import com.cinema.modules.booking.dto.response.ShowtimeSeatMapResponse;
import com.cinema.modules.booking.dto.response.ShowtimeSeatResponse;
import com.cinema.modules.booking.enums.SeatAvailability;
import com.cinema.modules.booking.enums.SeatZonePreference;
import com.cinema.modules.booking.service.interfaces.IShowtimeSeatMapService;
import com.cinema.modules.cinema.enums.ScreenType;
import com.cinema.modules.movie.enums.AgeRating;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SeatSuggestionServiceTest {

    @Mock
    private IShowtimeSeatMapService showtimeSeatMapService;

    @InjectMocks
    private SeatSuggestionService seatSuggestionService;

    @Test
    void rejectsQuantitiesOutsideTheBookingLimitBeforeReadingTheSeatMap() {
        AppException appException = assertThrows(AppException.class,
                () -> seatSuggestionService.suggestSeats(41L, 9, null, SeatZonePreference.CENTER));

        assertEquals(HttpStatus.BAD_REQUEST, appException.getStatus());
        verifyNoInteractions(showtimeSeatMapService);
    }

    @Test
    void returnsPricedOptionsAndCountsAvailableSeatsOfTheRequestedType() {
        Instant startTime = Instant.parse("2026-12-07T12:30:00Z");
        when(showtimeSeatMapService.getSeatMap(41L)).thenReturn(new ShowtimeSeatMapResponse(41L, 7L, "lat-mat-7",
                "Lật Mặt 7", null, null, AgeRating.C13, 120, 1L, "Star Cineplex Landmark", 3L, "Phòng 1",
                ScreenType.SCREEN_2D, startTime, startTime.plusSeconds(7200), startTime.minusSeconds(3600),
                List.of("A"), 4, List.of(
                        seat(1L, 1, "VIP", SeatAvailability.AVAILABLE, 95000),
                        seat(2L, 2, "VIP", SeatAvailability.AVAILABLE, 95000),
                        seat(3L, 3, "VIP", SeatAvailability.AVAILABLE, 95000),
                        seat(4L, 4, "STANDARD", SeatAvailability.SOLD, 80000))));

        SeatSuggestionResponse seatSuggestionResponse =
                seatSuggestionService.suggestSeats(41L, 3, " vip ", null);

        assertEquals("VIP", seatSuggestionResponse.seatTypeCode());
        assertEquals(SeatZonePreference.CENTER, seatSuggestionResponse.preference());
        assertEquals(3, seatSuggestionResponse.availableSeatCount());
        assertEquals(List.of("STANDARD", "VIP"), seatSuggestionResponse.hallSeatTypeCodes());
        assertEquals(1, seatSuggestionResponse.options().size());
        assertEquals(0, BigDecimal.valueOf(285000).compareTo(seatSuggestionResponse.options().getFirst().totalPrice()));
    }

    private static ShowtimeSeatResponse seat(
            Long seatId, int number, String type, SeatAvailability seatAvailability, long price) {
        return new ShowtimeSeatResponse(seatId, "A", number, type, 1, BigDecimal.valueOf(price), seatAvailability);
    }

    @Test
    void proposalAcceptsLooseLabelsAndPricesTheSeats() {
        when(showtimeSeatMapService.getSeatMap(41L)).thenReturn(seatMap(
                seat(1L, 1, "VIP", SeatAvailability.AVAILABLE, 95000),
                seat(2L, 2, "VIP", SeatAvailability.AVAILABLE, 95000),
                seat(3L, 3, "VIP", SeatAvailability.SOLD, 95000)));

        SeatHoldProposalResponse seatHoldProposalResponse =
                seatSuggestionService.proposeSeatHold(41L, List.of(" a2", "A1", "a 1"));

        assertEquals(List.of(1L, 2L), seatHoldProposalResponse.seats().stream().map(SuggestedSeatResponse::id).toList());
        assertEquals(0, BigDecimal.valueOf(190000).compareTo(seatHoldProposalResponse.totalPrice()));
    }

    @Test
    void proposalRejectsUnknownTakenOrGapLeavingSeats() {
        when(showtimeSeatMapService.getSeatMap(41L)).thenReturn(seatMap(
                seat(1L, 1, "STANDARD", SeatAvailability.AVAILABLE, 80000),
                seat(2L, 2, "STANDARD", SeatAvailability.AVAILABLE, 80000),
                seat(3L, 3, "STANDARD", SeatAvailability.AVAILABLE, 80000),
                seat(4L, 4, "STANDARD", SeatAvailability.HELD, 80000)));

        assertEquals("SEAT_NOT_FOUND", assertThrows(AppException.class,
                () -> seatSuggestionService.proposeSeatHold(41L, List.of("B1"))).getErrorCode());
        assertEquals("SEAT_ALREADY_HELD", assertThrows(AppException.class,
                () -> seatSuggestionService.proposeSeatHold(41L, List.of("A4"))).getErrorCode());
        AppException appException = assertThrows(AppException.class,
                () -> seatSuggestionService.proposeSeatHold(41L, List.of("A2")));
        assertEquals("SEAT_GAP_NOT_ALLOWED", appException.getErrorCode());
        assertTrue(appException.getMessage().contains("A1"));
    }

    @Test
    void proposalNeedsBetweenOneAndEightSeats() {
        assertThrows(AppException.class, () -> seatSuggestionService.proposeSeatHold(41L, List.of()));
        assertThrows(AppException.class, () -> seatSuggestionService.proposeSeatHold(41L,
                List.of("A1", "A2", "A3", "A4", "A5", "A6", "A7", "A8", "A9")));
        verifyNoInteractions(showtimeSeatMapService);
    }

    private static ShowtimeSeatMapResponse seatMap(ShowtimeSeatResponse... showtimeSeatResponses) {
        Instant startTime = Instant.parse("2026-12-07T12:30:00Z");
        return new ShowtimeSeatMapResponse(41L, 7L, "lat-mat-7", "Lật Mặt 7", null, null, AgeRating.C13, 120, 1L,
                "Star Cineplex Landmark", 3L, "Phòng 1", ScreenType.SCREEN_2D, startTime, startTime.plusSeconds(7200),
                startTime.minusSeconds(3600), List.of("A"), 4, List.of(showtimeSeatResponses));
    }
}
