package com.cinema.modules.ai.tool;

import com.cinema.common.exception.AppException;
import com.cinema.modules.ai.dto.response.AiMyTicketsCardResponse;
import com.cinema.modules.ai.dto.response.AiSeatHoldProposalCardResponse;
import com.cinema.modules.booking.dto.response.BookingDetailResponse;
import com.cinema.modules.booking.dto.response.BookingSeatResponse;
import com.cinema.modules.booking.dto.response.BookingShowtimeResponse;
import com.cinema.modules.booking.dto.response.BookingTicketResponse;
import com.cinema.modules.booking.dto.response.SeatHoldProposalResponse;
import com.cinema.modules.booking.dto.response.SuggestedSeatResponse;
import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.booking.service.interfaces.IBookingDetailService;
import com.cinema.modules.booking.service.interfaces.ISeatSuggestionService;
import com.cinema.modules.cinema.enums.ScreenType;
import com.cinema.modules.movie.enums.AgeRating;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiBookingToolsTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");

    @Mock
    private ISeatSuggestionService seatSuggestionService;

    @Mock
    private IBookingDetailService bookingDetailService;

    private AiBookingTools aiBookingTools;
    private AiToolSession aiToolSession;

    @BeforeEach
    void setUp() {
        aiBookingTools = new AiBookingTools(seatSuggestionService, bookingDetailService, Clock.fixed(NOW, ZoneOffset.UTC));
        aiToolSession = new AiToolSession();
    }

    @Test
    void proposalCreatesAConfirmationCardWithoutHoldingSeats() {
        SeatHoldProposalResponse seatHoldProposalResponse = new SeatHoldProposalResponse(41L, 7L, "lat-mat-7",
                "Lật Mặt 7", null, "Star Cineplex Landmark", "Phòng 1", ScreenType.SCREEN_2D,
                Instant.parse("2026-12-07T12:30:00Z"), List.of(
                        new SuggestedSeatResponse(148L, "E", 5, "VIP", 1, BigDecimal.valueOf(105000)),
                        new SuggestedSeatResponse(149L, "E", 6, "VIP", 1, BigDecimal.valueOf(105000))),
                BigDecimal.valueOf(210000));
        when(seatSuggestionService.proposeSeatHold(41L, List.of("E5", "E6"))).thenReturn(seatHoldProposalResponse);

        String result = aiBookingTools.proposeSeatHold(41L, List.of("E5", "E6"),
                AiToolSupport.toolContext(aiToolSession, null));

        assertTrue(result.contains("Đã tạo thẻ đề xuất giữ ghế E5, E6"));
        assertTrue(result.contains("tổng 210.000đ"));
        assertTrue(result.contains("CHƯA được giữ"));
        assertTrue(result.contains("chưa đăng nhập"));
        assertEquals(seatHoldProposalResponse,
                assertInstanceOf(AiSeatHoldProposalCardResponse.class, aiToolSession.cards().getFirst()).proposal());
    }

    @Test
    void proposalErrorsGoBackToTheModelWithoutACard() {
        when(seatSuggestionService.proposeSeatHold(41L, List.of("E4")))
                .thenThrow(new AppException("Ghế E4 đang được giữ hoặc đã bán", HttpStatus.CONFLICT, "SEAT_ALREADY_HELD"));

        String result = aiBookingTools.proposeSeatHold(41L, List.of("E4"), AiToolSupport.toolContext(aiToolSession, 5L));

        assertTrue(result.startsWith("Không tạo được đề xuất giữ ghế: Ghế E4 đang được giữ hoặc đã bán."));
        assertTrue(aiToolSession.cards().isEmpty());
    }

    @Test
    void guestsCannotReadTickets() {
        String result = aiBookingTools.getMyTickets(AiToolSupport.toolContext(aiToolSession, null));

        assertTrue(result.contains("chưa đăng nhập"));
        verifyNoInteractions(bookingDetailService);
    }

    @Test
    void listsOnlyUpcomingPaidTicketsOfTheCurrentUserAndThePendingBooking() {
        when(bookingDetailService.findMyBookings(5L)).thenReturn(List.of(
                booking("BK-OLD", BookingStatus.PAID, "2026-12-06T12:00:00Z", true),
                booking("BK-REFUND", BookingStatus.REFUNDED, "2026-12-08T12:00:00Z", false),
                booking("BK-LATER", BookingStatus.PAID, "2026-12-09T12:00:00Z", false),
                booking("BK-TONIGHT", BookingStatus.PAID, "2026-12-07T12:30:00Z", true)));
        when(bookingDetailService.findPendingBooking(5L))
                .thenReturn(Optional.of(booking("BK-PENDING", BookingStatus.PENDING, "2026-12-07T14:00:00Z", false)));

        String result = aiBookingTools.getMyTickets(AiToolSupport.toolContext(aiToolSession, 5L));

        AiMyTicketsCardResponse aiMyTicketsCardResponse =
                assertInstanceOf(AiMyTicketsCardResponse.class, aiToolSession.cards().getFirst());
        assertEquals(List.of("BK-TONIGHT", "BK-LATER"), aiMyTicketsCardResponse.bookings().stream()
                .map(aiTicketSummaryResponse -> aiTicketSummaryResponse.bookingCode()).toList());
        assertEquals("BK-PENDING", aiMyTicketsCardResponse.pendingBooking().bookingCode());
        assertEquals(1, aiMyTicketsCardResponse.bookings().getFirst().checkedInCount());
        assertFalse(result.contains("BK-OLD"));
        assertFalse(result.contains("data:image"));
        assertTrue(result.contains("Đơn đang chờ thanh toán"));
    }

    @Test
    void saysSoWhenThereIsNothingUpcoming() {
        when(bookingDetailService.findMyBookings(5L))
                .thenReturn(List.of(booking("BK-OLD", BookingStatus.PAID, "2026-12-06T12:00:00Z", false)));
        when(bookingDetailService.findPendingBooking(5L)).thenReturn(Optional.empty());

        String result = aiBookingTools.getMyTickets(AiToolSupport.toolContext(aiToolSession, 5L));

        assertTrue(result.startsWith("Khách không có vé nào"));
        assertTrue(aiToolSession.cards().isEmpty());
        assertNull(AiToolSupport.userId(AiToolSupport.toolContext(aiToolSession, null)));
    }

    private static BookingDetailResponse booking(
            String bookingCode, BookingStatus bookingStatus, String startTime, boolean checkedIn) {
        Instant startInstant = Instant.parse(startTime);
        BookingShowtimeResponse bookingShowtimeResponse = new BookingShowtimeResponse(41L, startInstant,
                startInstant.plusSeconds(7200), 7L, "lat-mat-7", "Lật Mặt 7", null, AgeRating.C13, 120, 2L,
                "Star Cineplex Landmark", 3L, "Phòng 1", ScreenType.SCREEN_2D);
        List<BookingTicketResponse> bookingTicketResponses = bookingStatus == BookingStatus.PENDING ? List.of() : List.of(
                new BookingTicketResponse(1L, "T1", 148L, "E5", BigDecimal.valueOf(105000), checkedIn, null),
                new BookingTicketResponse(2L, "T2", 149L, "E6", BigDecimal.valueOf(105000), false, null));
        return new BookingDetailResponse(1L, bookingCode, bookingStatus, NOW, NOW.plusSeconds(600), NOW,
                bookingShowtimeResponse, List.of(
                        new BookingSeatResponse(148L, "E5", "Ghế VIP", "VIP", BigDecimal.valueOf(105000)),
                        new BookingSeatResponse(149L, "E6", "Ghế VIP", "VIP", BigDecimal.valueOf(105000))),
                List.of(), BigDecimal.valueOf(210000), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.valueOf(210000),
                BigDecimal.valueOf(210000), bookingTicketResponses, "data:image/png;base64,QR", 0, BigDecimal.ZERO);
    }
}
