package com.cinema.modules.booking.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.booking.dto.response.SeatSuggestionOptionResponse;
import com.cinema.modules.booking.dto.response.SeatSuggestionResponse;
import com.cinema.modules.booking.dto.response.ShowtimeSeatMapResponse;
import com.cinema.modules.booking.dto.response.ShowtimeSeatResponse;
import com.cinema.modules.booking.dto.response.SuggestedSeatResponse;
import com.cinema.modules.booking.enums.SeatAvailability;
import com.cinema.modules.booking.enums.SeatZonePreference;
import com.cinema.modules.booking.model.BookingRules;
import com.cinema.modules.booking.model.SeatBlock;
import com.cinema.modules.booking.service.interfaces.ISeatSuggestionService;
import com.cinema.modules.booking.service.interfaces.IShowtimeSeatMapService;
import com.cinema.modules.booking.util.SeatSuggestionPlanner;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class SeatSuggestionService implements ISeatSuggestionService {

    static final int MAX_OPTIONS = 3;

    private final IShowtimeSeatMapService showtimeSeatMapService;

    @Override
    public SeatSuggestionResponse suggestSeats(
            Long showtimeId, int quantity, String seatTypeCode, SeatZonePreference seatZonePreference) {
        if (quantity < 1 || quantity > BookingRules.MAX_SEATS_PER_BOOKING) {
            throw new AppException("Số ghế cần gợi ý phải từ 1 đến " + BookingRules.MAX_SEATS_PER_BOOKING,
                    HttpStatus.BAD_REQUEST, "INVALID_SEAT_QUANTITY");
        }
        ShowtimeSeatMapResponse showtimeSeatMapResponse = showtimeSeatMapService.getSeatMap(showtimeId);
        String normalizedSeatTypeCode = seatTypeCode == null || seatTypeCode.isBlank()
                ? null
                : seatTypeCode.strip().toUpperCase(Locale.ROOT);
        SeatZonePreference effectiveSeatZonePreference =
                seatZonePreference == null ? SeatZonePreference.CENTER : seatZonePreference;
        List<ShowtimeSeatResponse> showtimeSeatResponses = showtimeSeatMapResponse.seats();
        List<SeatBlock> seatBlocks = SeatSuggestionPlanner.plan(showtimeSeatResponses,
                showtimeSeatMapResponse.columns(), quantity, normalizedSeatTypeCode, effectiveSeatZonePreference,
                MAX_OPTIONS);
        int availableSeatCount = (int) showtimeSeatResponses.stream()
                .filter(showtimeSeatResponse -> showtimeSeatResponse.state() == SeatAvailability.AVAILABLE
                        && SeatSuggestionPlanner.matchesSeatType(showtimeSeatResponse, normalizedSeatTypeCode))
                .count();
        List<String> hallSeatTypeCodes = showtimeSeatResponses.stream()
                .map(ShowtimeSeatResponse::type)
                .distinct()
                .sorted()
                .toList();
        return new SeatSuggestionResponse(
                showtimeSeatMapResponse.showtimeId(),
                showtimeSeatMapResponse.movieId(),
                showtimeSeatMapResponse.movieSlug(),
                showtimeSeatMapResponse.movieTitle(),
                showtimeSeatMapResponse.cinemaName(),
                showtimeSeatMapResponse.hallName(),
                showtimeSeatMapResponse.screenType(),
                showtimeSeatMapResponse.startTime(),
                quantity,
                normalizedSeatTypeCode,
                effectiveSeatZonePreference,
                availableSeatCount,
                hallSeatTypeCodes,
                seatBlocks.stream().map(SeatSuggestionService::toOption).toList());
    }

    private static SeatSuggestionOptionResponse toOption(SeatBlock seatBlock) {
        List<SuggestedSeatResponse> suggestedSeatResponses = seatBlock.seats().stream()
                .map(showtimeSeatResponse -> new SuggestedSeatResponse(
                        showtimeSeatResponse.id(),
                        showtimeSeatResponse.row(),
                        showtimeSeatResponse.number(),
                        showtimeSeatResponse.type(),
                        showtimeSeatResponse.span(),
                        showtimeSeatResponse.price()))
                .toList();
        BigDecimal totalPrice = suggestedSeatResponses.stream()
                .map(SuggestedSeatResponse::price)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new SeatSuggestionOptionResponse(suggestedSeatResponses, totalPrice, seatBlock.nearAisle());
    }
}
