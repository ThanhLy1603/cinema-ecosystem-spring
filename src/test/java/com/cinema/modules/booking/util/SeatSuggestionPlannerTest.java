package com.cinema.modules.booking.util;

import com.cinema.modules.booking.dto.response.ShowtimeSeatResponse;
import com.cinema.modules.booking.enums.SeatAvailability;
import com.cinema.modules.booking.enums.SeatZonePreference;
import com.cinema.modules.booking.model.SeatBlock;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeatSuggestionPlannerTest {

    @Test
    void prefersTheMiddleOfARowSlightlyBehindTheCenterOfTheHall() {
        List<ShowtimeSeatResponse> showtimeSeatResponses = hall(
                "oooooooooo",
                "oooooooooo",
                "oooooooooo",
                "oooooooooo",
                "oooooooooo");

        List<SeatBlock> seatBlocks = SeatSuggestionPlanner.plan(showtimeSeatResponses, 10, 2, null,
                SeatZonePreference.CENTER, 3);

        assertEquals(3, seatBlocks.size());
        assertEquals(List.of("D5", "D6"), labels(seatBlocks.getFirst()));
        assertEquals(3, seatBlocks.stream().map(seatBlock -> seatBlock.seats().getFirst().row()).distinct().count());
    }

    @Test
    void neverLeavesASingleEmptySeatNextToTheBlock() {
        List<ShowtimeSeatResponse> showtimeSeatResponses = hall("xoooxxxxxx");

        assertTrue(SeatSuggestionPlanner.plan(showtimeSeatResponses, 10, 2, null, SeatZonePreference.CENTER, 3)
                .isEmpty());
        List<SeatBlock> seatBlocks =
                SeatSuggestionPlanner.plan(showtimeSeatResponses, 10, 3, null, SeatZonePreference.CENTER, 3);
        assertEquals(List.of("A2", "A3", "A4"), labels(seatBlocks.getFirst()));
    }

    @Test
    void keepsTheBlockOnOneSideOfAnAisle() {
        List<ShowtimeSeatResponse> showtimeSeatResponses = hall("oooo.oooo");

        assertTrue(SeatSuggestionPlanner.plan(showtimeSeatResponses, 9, 5, null, SeatZonePreference.CENTER, 3)
                .isEmpty());
        SeatBlock seatBlock =
                SeatSuggestionPlanner.plan(showtimeSeatResponses, 9, 4, null, SeatZonePreference.CENTER, 3).getFirst();
        assertTrue(seatBlock.nearAisle());
        assertEquals(4, seatBlock.seats().size());
    }

    @Test
    void aislePreferenceTouchesAGapOrTheEndOfTheRow() {
        List<ShowtimeSeatResponse> showtimeSeatResponses = hall(
                "oooooooooooo",
                "oooooooooooo",
                "oooooo.ooooo",
                "oooooooooooo");

        SeatBlock seatBlock = SeatSuggestionPlanner.plan(showtimeSeatResponses, 12, 2, null,
                SeatZonePreference.AISLE, 1).getFirst();

        assertTrue(seatBlock.nearAisle());
        assertEquals(List.of("C5", "C6"), labels(seatBlock));
    }

    @Test
    void backPreferencePicksTheLastRowAndFrontPreferencePicksTheSecondRow() {
        List<ShowtimeSeatResponse> showtimeSeatResponses = hall(
                "oooooo",
                "oooooo",
                "oooooo",
                "oooooo",
                "oooooo",
                "oooooo");

        assertEquals("F", SeatSuggestionPlanner.plan(showtimeSeatResponses, 6, 2, null, SeatZonePreference.BACK, 1)
                .getFirst().seats().getFirst().row());
        assertEquals("B", SeatSuggestionPlanner.plan(showtimeSeatResponses, 6, 2, null, SeatZonePreference.FRONT, 1)
                .getFirst().seats().getFirst().row());
    }

    @Test
    void skipsCoupleSeatsUnlessTheyAreRequested() {
        List<ShowtimeSeatResponse> showtimeSeatResponses = hall("S_S_S_S_");

        assertTrue(SeatSuggestionPlanner.plan(showtimeSeatResponses, 8, 1, null, SeatZonePreference.CENTER, 3)
                .isEmpty());
        SeatBlock seatBlock = SeatSuggestionPlanner.plan(showtimeSeatResponses, 8, 2, "SWEETBOX",
                SeatZonePreference.CENTER, 3).getFirst();
        assertEquals(List.of("A1", "A3"), labels(seatBlock));
    }

    @Test
    void filtersBySeatTypeAndSkipsSeatsThatAreNotAvailable() {
        List<ShowtimeSeatResponse> showtimeSeatResponses = hall(
                "oooooooo",
                "vvvhvvvv");

        List<SeatBlock> seatBlocks =
                SeatSuggestionPlanner.plan(showtimeSeatResponses, 8, 2, "VIP", SeatZonePreference.CENTER, 3);

        assertEquals(1, seatBlocks.size());
        assertFalse(labels(seatBlocks.getFirst()).contains("B4"));
        assertTrue(seatBlocks.getFirst().seats().stream()
                .allMatch(showtimeSeatResponse -> showtimeSeatResponse.type().equals("VIP")));
    }

    private static List<ShowtimeSeatResponse> hall(String... rowPatterns) {
        List<ShowtimeSeatResponse> showtimeSeatResponses = new ArrayList<>();
        long seatId = 1;
        for (int rowIndex = 0; rowIndex < rowPatterns.length; rowIndex++) {
            String row = String.valueOf((char) ('A' + rowIndex));
            String rowPattern = rowPatterns[rowIndex];
            for (int column = 1; column <= rowPattern.length(); column++) {
                char cell = rowPattern.charAt(column - 1);
                ShowtimeSeatResponse showtimeSeatResponse = switch (cell) {
                    case 'o' -> seat(seatId, row, column, "STANDARD", 1, SeatAvailability.AVAILABLE);
                    case 'x' -> seat(seatId, row, column, "STANDARD", 1, SeatAvailability.SOLD);
                    case 'v' -> seat(seatId, row, column, "VIP", 1, SeatAvailability.AVAILABLE);
                    case 'h' -> seat(seatId, row, column, "VIP", 1, SeatAvailability.HELD);
                    case 'S' -> seat(seatId, row, column, "SWEETBOX", 2, SeatAvailability.AVAILABLE);
                    default -> null;
                };
                if (showtimeSeatResponse != null) {
                    showtimeSeatResponses.add(showtimeSeatResponse);
                    seatId++;
                }
            }
        }
        return showtimeSeatResponses;
    }

    private static ShowtimeSeatResponse seat(
            long seatId, String row, int number, String type, int span, SeatAvailability seatAvailability) {
        return new ShowtimeSeatResponse(seatId, row, number, type, span, BigDecimal.valueOf(90000), seatAvailability);
    }

    private static List<String> labels(SeatBlock seatBlock) {
        return seatBlock.seats().stream()
                .map(showtimeSeatResponse -> showtimeSeatResponse.row() + showtimeSeatResponse.number())
                .toList();
    }
}
