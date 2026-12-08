package com.cinema.modules.booking.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.booking.dto.response.SeatHoldProposalResponse;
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
import com.cinema.modules.booking.util.SeatGapRule;
import com.cinema.modules.booking.util.SeatSuggestionPlanner;
import com.cinema.modules.cinema.dto.response.SeatLayoutSeatResponse;
import com.cinema.modules.cinema.enums.SeatStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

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

    @Override
    public SeatHoldProposalResponse proposeSeatHold(Long showtimeId, List<String> seatLabels) {
        Set<String> normalizedSeatLabels = normalizeSeatLabels(seatLabels);
        if (normalizedSeatLabels.isEmpty() || normalizedSeatLabels.size() > BookingRules.MAX_SEATS_PER_BOOKING) {
            throw new AppException("Cần chọn từ 1 đến " + BookingRules.MAX_SEATS_PER_BOOKING + " ghế",
                    HttpStatus.BAD_REQUEST, "INVALID_SEAT_QUANTITY");
        }
        ShowtimeSeatMapResponse showtimeSeatMapResponse = showtimeSeatMapService.getSeatMap(showtimeId);
        Map<String, ShowtimeSeatResponse> showtimeSeatsByLabel = showtimeSeatMapResponse.seats().stream()
                .collect(Collectors.toMap(SeatSuggestionService::labelOf, Function.identity(),
                        (firstShowtimeSeat, secondShowtimeSeat) -> firstShowtimeSeat));
        List<String> unknownSeatLabels = normalizedSeatLabels.stream()
                .filter(seatLabel -> !showtimeSeatsByLabel.containsKey(seatLabel))
                .toList();
        if (!unknownSeatLabels.isEmpty()) {
            throw new AppException("Phòng chiếu không có ghế " + String.join(", ", unknownSeatLabels),
                    HttpStatus.NOT_FOUND, "SEAT_NOT_FOUND");
        }
        List<ShowtimeSeatResponse> proposedShowtimeSeats = normalizedSeatLabels.stream()
                .map(showtimeSeatsByLabel::get)
                .sorted(Comparator.comparing(ShowtimeSeatResponse::row).thenComparingInt(ShowtimeSeatResponse::number))
                .toList();
        List<String> unavailableSeatLabels = proposedShowtimeSeats.stream()
                .filter(showtimeSeatResponse -> showtimeSeatResponse.state() != SeatAvailability.AVAILABLE)
                .map(SeatSuggestionService::labelOf)
                .toList();
        if (!unavailableSeatLabels.isEmpty()) {
            throw new AppException("Ghế " + String.join(", ", unavailableSeatLabels) + " đang được giữ hoặc đã bán",
                    HttpStatus.CONFLICT, "SEAT_ALREADY_HELD");
        }
        List<String> orphanSeatLabels = findOrphanSeatLabels(showtimeSeatMapResponse.seats(), proposedShowtimeSeats);
        if (!orphanSeatLabels.isEmpty()) {
            throw new AppException("Chọn như vậy sẽ để trống 1 ghế lẻ " + String.join(", ", orphanSeatLabels)
                    + ", hãy chọn thêm hoặc đổi ghế", HttpStatus.UNPROCESSABLE_ENTITY, "SEAT_GAP_NOT_ALLOWED");
        }
        List<SuggestedSeatResponse> suggestedSeatResponses = proposedShowtimeSeats.stream()
                .map(SeatSuggestionService::toSuggestedSeat)
                .toList();
        return new SeatHoldProposalResponse(
                showtimeSeatMapResponse.showtimeId(),
                showtimeSeatMapResponse.movieId(),
                showtimeSeatMapResponse.movieSlug(),
                showtimeSeatMapResponse.movieTitle(),
                showtimeSeatMapResponse.posterUrl(),
                showtimeSeatMapResponse.cinemaName(),
                showtimeSeatMapResponse.hallName(),
                showtimeSeatMapResponse.screenType(),
                showtimeSeatMapResponse.startTime(),
                suggestedSeatResponses,
                sumPrices(suggestedSeatResponses));
    }

    private static Set<String> normalizeSeatLabels(List<String> seatLabels) {
        if (seatLabels == null) {
            return Set.of();
        }
        return seatLabels.stream()
                .filter(seatLabel -> seatLabel != null && !seatLabel.isBlank())
                .map(seatLabel -> seatLabel.replaceAll("\\s+", "").toUpperCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static List<String> findOrphanSeatLabels(
            List<ShowtimeSeatResponse> showtimeSeatResponses, List<ShowtimeSeatResponse> proposedShowtimeSeats) {
        List<SeatLayoutSeatResponse> seatLayoutSeatResponses = showtimeSeatResponses.stream()
                .map(showtimeSeatResponse -> new SeatLayoutSeatResponse(showtimeSeatResponse.id(),
                        showtimeSeatResponse.row(), showtimeSeatResponse.number(), showtimeSeatResponse.type(),
                        BigDecimal.ZERO, showtimeSeatResponse.span(), SeatStatus.ACTIVE))
                .toList();
        Set<Long> selectedSeatIds = proposedShowtimeSeats.stream()
                .map(ShowtimeSeatResponse::id)
                .collect(Collectors.toSet());
        Set<Long> blockedSeatIds = showtimeSeatResponses.stream()
                .filter(showtimeSeatResponse -> showtimeSeatResponse.state() != SeatAvailability.AVAILABLE)
                .map(ShowtimeSeatResponse::id)
                .collect(Collectors.toSet());
        return SeatGapRule.findOrphanSeatLabels(seatLayoutSeatResponses, selectedSeatIds, blockedSeatIds);
    }

    private static String labelOf(ShowtimeSeatResponse showtimeSeatResponse) {
        return showtimeSeatResponse.row().toUpperCase(Locale.ROOT) + showtimeSeatResponse.number();
    }

    private static SuggestedSeatResponse toSuggestedSeat(ShowtimeSeatResponse showtimeSeatResponse) {
        return new SuggestedSeatResponse(
                showtimeSeatResponse.id(),
                showtimeSeatResponse.row(),
                showtimeSeatResponse.number(),
                showtimeSeatResponse.type(),
                showtimeSeatResponse.span(),
                showtimeSeatResponse.price());
    }

    private static BigDecimal sumPrices(List<SuggestedSeatResponse> suggestedSeatResponses) {
        return suggestedSeatResponses.stream()
                .map(SuggestedSeatResponse::price)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static SeatSuggestionOptionResponse toOption(SeatBlock seatBlock) {
        List<SuggestedSeatResponse> suggestedSeatResponses = seatBlock.seats().stream()
                .map(SeatSuggestionService::toSuggestedSeat)
                .toList();
        return new SeatSuggestionOptionResponse(suggestedSeatResponses, sumPrices(suggestedSeatResponses),
                seatBlock.nearAisle());
    }
}
