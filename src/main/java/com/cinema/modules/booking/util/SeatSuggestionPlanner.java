package com.cinema.modules.booking.util;

import com.cinema.modules.booking.dto.response.ShowtimeSeatResponse;
import com.cinema.modules.booking.enums.SeatAvailability;
import com.cinema.modules.booking.enums.SeatZonePreference;
import com.cinema.modules.booking.model.SeatBlock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

public final class SeatSuggestionPlanner {

    static final double CENTER_ROW_POSITION = 0.65;
    static final double FRONT_ROW_POSITION = 0.15;
    static final double BACK_ROW_POSITION = 1.0;

    private SeatSuggestionPlanner() {
    }

    public static List<SeatBlock> plan(
            List<ShowtimeSeatResponse> showtimeSeats,
            int columns,
            int quantity,
            String seatTypeCode,
            SeatZonePreference seatZonePreference,
            int maxOptions) {
        if (quantity <= 0 || maxOptions <= 0 || showtimeSeats.isEmpty()) {
            return List.of();
        }
        Map<String, List<ShowtimeSeatResponse>> seatsByRow = groupByRow(showtimeSeats);
        List<String> rows = new ArrayList<>(seatsByRow.keySet());
        int hallColumns = Math.max(columns, lastColumn(showtimeSeats));
        List<SeatBlock> rowBestSeatBlocks = new ArrayList<>();
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            double rowPosition = rows.size() == 1 ? CENTER_ROW_POSITION : (double) rowIndex / (rows.size() - 1);
            findBestBlockInRow(seatsByRow.get(rows.get(rowIndex)), rowPosition, hallColumns, quantity, seatTypeCode,
                    seatZonePreference).ifPresent(rowBestSeatBlocks::add);
        }
        return rowBestSeatBlocks.stream()
                .sorted(Comparator.comparingDouble(SeatBlock::score))
                .limit(maxOptions)
                .toList();
    }

    public static boolean matchesSeatType(ShowtimeSeatResponse showtimeSeatResponse, String seatTypeCode) {
        return seatTypeCode == null
                ? showtimeSeatResponse.span() == 1
                : showtimeSeatResponse.type().equalsIgnoreCase(seatTypeCode);
    }

    private static Map<String, List<ShowtimeSeatResponse>> groupByRow(List<ShowtimeSeatResponse> showtimeSeats) {
        Map<String, List<ShowtimeSeatResponse>> seatsByRow = new TreeMap<>();
        showtimeSeats.stream()
                .sorted(Comparator.comparing(ShowtimeSeatResponse::row).thenComparingInt(ShowtimeSeatResponse::number))
                .forEach(showtimeSeatResponse -> seatsByRow
                        .computeIfAbsent(showtimeSeatResponse.row(), row -> new ArrayList<>())
                        .add(showtimeSeatResponse));
        return seatsByRow;
    }

    private static int lastColumn(List<ShowtimeSeatResponse> showtimeSeats) {
        return showtimeSeats.stream()
                .mapToInt(showtimeSeatResponse -> showtimeSeatResponse.number() + showtimeSeatResponse.span() - 1)
                .max()
                .orElse(0);
    }

    private static Optional<SeatBlock> findBestBlockInRow(
            List<ShowtimeSeatResponse> rowSeats,
            double rowPosition,
            int hallColumns,
            int quantity,
            String seatTypeCode,
            SeatZonePreference seatZonePreference) {
        SeatBlock bestSeatBlock = null;
        for (int start = 0; start + quantity <= rowSeats.size(); start++) {
            int end = start + quantity - 1;
            if (!isSelectableBlock(rowSeats, start, end, seatTypeCode)
                    || leavesOrphanSeat(rowSeats, start, -1)
                    || leavesOrphanSeat(rowSeats, end, 1)) {
                continue;
            }
            List<ShowtimeSeatResponse> blockSeats = List.copyOf(rowSeats.subList(start, end + 1));
            boolean nearAisle = !isAdjacent(rowSeats, start, start - 1) || !isAdjacent(rowSeats, end, end + 1);
            double score = score(blockSeats, nearAisle, rowPosition, hallColumns, seatZonePreference);
            if (bestSeatBlock == null || score < bestSeatBlock.score()) {
                bestSeatBlock = new SeatBlock(blockSeats, nearAisle, score);
            }
        }
        return Optional.ofNullable(bestSeatBlock);
    }

    private static boolean isSelectableBlock(List<ShowtimeSeatResponse> rowSeats, int start, int end, String seatTypeCode) {
        for (int i = start; i <= end; i++) {
            ShowtimeSeatResponse showtimeSeatResponse = rowSeats.get(i);
            if (!isAvailable(showtimeSeatResponse) || !matchesSeatType(showtimeSeatResponse, seatTypeCode)) {
                return false;
            }
            if (i < end && !isAdjacent(rowSeats, i, i + 1)) {
                return false;
            }
        }
        return true;
    }

    private static boolean leavesOrphanSeat(List<ShowtimeSeatResponse> rowSeats, int edgeIndex, int direction) {
        int freeIndex = edgeIndex + direction;
        if (!isAdjacent(rowSeats, edgeIndex, freeIndex) || !isAvailable(rowSeats.get(freeIndex))) {
            return false;
        }
        int beyondIndex = freeIndex + direction;
        return !(isAdjacent(rowSeats, freeIndex, beyondIndex) && isAvailable(rowSeats.get(beyondIndex)));
    }

    private static boolean isAdjacent(List<ShowtimeSeatResponse> rowSeats, int firstIndex, int secondIndex) {
        if (secondIndex < 0 || secondIndex >= rowSeats.size() || firstIndex < 0 || firstIndex >= rowSeats.size()) {
            return false;
        }
        ShowtimeSeatResponse leftShowtimeSeat = rowSeats.get(Math.min(firstIndex, secondIndex));
        ShowtimeSeatResponse rightShowtimeSeat = rowSeats.get(Math.max(firstIndex, secondIndex));
        return leftShowtimeSeat.number() + leftShowtimeSeat.span() == rightShowtimeSeat.number();
    }

    private static boolean isAvailable(ShowtimeSeatResponse showtimeSeatResponse) {
        return showtimeSeatResponse.state() == SeatAvailability.AVAILABLE;
    }

    private static double score(
            List<ShowtimeSeatResponse> blockSeats,
            boolean nearAisle,
            double rowPosition,
            int hallColumns,
            SeatZonePreference seatZonePreference) {
        ShowtimeSeatResponse firstShowtimeSeat = blockSeats.getFirst();
        ShowtimeSeatResponse lastShowtimeSeat = blockSeats.getLast();
        double blockCenter = (firstShowtimeSeat.number() + lastShowtimeSeat.number() + lastShowtimeSeat.span() - 1) / 2.0;
        double hallCenter = (hallColumns + 1) / 2.0;
        double horizontalDistance = Math.abs(blockCenter - hallCenter) / Math.max(1.0, hallColumns / 2.0);
        return switch (seatZonePreference) {
            case CENTER -> horizontalDistance + 1.2 * Math.abs(rowPosition - CENTER_ROW_POSITION);
            case FRONT -> 0.6 * horizontalDistance + 2.0 * Math.abs(rowPosition - FRONT_ROW_POSITION);
            case BACK -> 0.6 * horizontalDistance + 2.0 * Math.abs(rowPosition - BACK_ROW_POSITION);
            case AISLE -> (nearAisle ? 0.0 : 1.5) + 0.4 * horizontalDistance
                    + 0.8 * Math.abs(rowPosition - CENTER_ROW_POSITION);
        };
    }
}
