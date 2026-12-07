package com.cinema.modules.staff.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record StatisticsReportResponse(
        LocalDate previousFrom,
        LocalDate previousTo,
        Totals current,
        Totals previous,
        List<DailySales> daily,
        List<CinemaStatistics> cinemas,
        List<MovieStatistics> movies) {

    public record Totals(
            BigDecimal receivedAmount,
            BigDecimal refundedAmount,
            BigDecimal netAmount,
            long ticketsSold,
            long completedShowtimes,
            long occupiedSeats,
            long sellableSeats) {}

    public record DailySales(
            LocalDate date, BigDecimal receivedAmount, BigDecimal refundedAmount, long ticketsSold) {}

    public record CinemaStatistics(long cinemaId, String cinemaName, Totals totals) {}

    public record MovieStatistics(
            long movieId, String movieTitle, long completedShowtimes, long occupiedSeats, long sellableSeats) {}
}
