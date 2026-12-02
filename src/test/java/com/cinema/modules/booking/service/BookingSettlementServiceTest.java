package com.cinema.modules.booking.service;

import com.cinema.modules.booking.event.BookingClosedEvent;
import com.cinema.modules.showtime.service.interfaces.IShowtimeQueryService;
import com.cinema.modules.promotion.service.interfaces.IPromotionUsageService;
import com.cinema.modules.promotion.dto.response.AppliedPromotionResponse;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.showtime.dto.response.ShowtimeInfoResponse;
import com.cinema.modules.showtime.enums.ShowtimeStatus;
import com.cinema.common.exception.AppException;
import com.cinema.modules.booking.dto.message.SeatStateChange;
import com.cinema.modules.booking.dto.response.PayableBookingResponse;
import com.cinema.modules.booking.entity.Booking;
import com.cinema.modules.booking.entity.SeatReservation;
import com.cinema.modules.booking.entity.Ticket;
import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.booking.enums.SalesChannel;
import com.cinema.modules.booking.enums.SeatAvailability;
import com.cinema.modules.booking.enums.SeatReservationStatus;
import com.cinema.modules.booking.enums.SettlementOutcome;
import com.cinema.modules.booking.event.BookingPaidEvent;
import com.cinema.modules.booking.repository.BookingFnbDetailRepository;
import com.cinema.modules.booking.repository.BookingRepository;
import com.cinema.modules.booking.repository.SeatReservationRepository;
import com.cinema.modules.booking.repository.TicketRepository;
import com.cinema.modules.booking.service.interfaces.ISeatStatusBroadcaster;
import com.cinema.modules.promotion.dto.response.PointsQuoteResponse;
import com.cinema.modules.promotion.service.interfaces.ILoyaltyService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingSettlementServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-11T03:00:00Z");
    private static final Long BOOKING_ID = 100L;
    private static final Long USER_ID = 5L;
    private static final Long SHOWTIME_ID = 20L;
    private static final BigDecimal PAID_AMOUNT = new BigDecimal("215000.00");

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private SeatReservationRepository seatReservationRepository;

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private BookingFnbDetailRepository bookingFnbDetailRepository;

    @Mock
    private SeatGapChecker seatGapChecker;

    @Mock
    private ISeatStatusBroadcaster seatStatusBroadcaster;

    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    @Mock
    private IShowtimeQueryService showtimeQueryService;

    @Mock
    private IPromotionUsageService promotionUsageService;

    @Mock
    private ILoyaltyService loyaltyService;

    private BookingSettlementService bookingSettlementService;
    private Booking booking;

    @BeforeEach
    void setUp() {
        TransactionSynchronizationManager.initSynchronization();
        bookingSettlementService = new BookingSettlementService(
                bookingRepository,
                seatReservationRepository,
                ticketRepository,
                bookingFnbDetailRepository,
                seatGapChecker,
                new TicketCodeGenerator(),
                seatStatusBroadcaster,
                applicationEventPublisher,
                Clock.fixed(NOW, ZoneOffset.UTC),
                new BookingAmountUpdater(
                        bookingFnbDetailRepository, seatReservationRepository, showtimeQueryService, promotionUsageService),
                promotionUsageService,
                loyaltyService);
        booking = new Booking();
        booking.setId(BOOKING_ID);
        booking.setBookingCode("BK123");
        booking.setUserId(USER_ID);
        booking.setShowtimeId(SHOWTIME_ID);
        booking.setStatus(BookingStatus.PENDING);
        booking.setExpiresAt(NOW.plusSeconds(300));
        booking.setTotalAmount(new BigDecimal("215000"));
        booking.setFinalAmount(new BigDecimal("215000"));
        lenient().when(bookingRepository.findByIdForUpdate(BOOKING_ID)).thenReturn(Optional.of(booking));
        lenient().when(loyaltyService.quoteRedemption(any(), any(), anyInt()))
                .thenReturn(new PointsQuoteResponse(0, 0, 0, BigDecimal.ZERO));
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    private SeatReservation reservation(Long seatId, SeatReservationStatus status, String price) {
        SeatReservation seatReservation = new SeatReservation();
        seatReservation.setShowtimeId(SHOWTIME_ID);
        seatReservation.setSeatId(seatId);
        seatReservation.setBookingId(BOOKING_ID);
        seatReservation.setUserId(USER_ID);
        seatReservation.setStatus(status);
        seatReservation.setPrice(price == null ? null : new BigDecimal(price));
        return seatReservation;
    }

    @Test
    void pendingBookingWithHeldSeatsBecomesPaidWithOneUniqueTicketPerSeatAndPublishesTheEvent() {
        when(seatReservationRepository.findByBookingIdOrderBySeatId(BOOKING_ID)).thenReturn(List.of(
                reservation(11L, SeatReservationStatus.HELD, "90000"), reservation(12L, SeatReservationStatus.HELD, "100000")));

        booking.setOnlinePaymentReference("VN123");
        SettlementOutcome settlementOutcome = bookingSettlementService.settlePaidBooking(BOOKING_ID, PAID_AMOUNT, "VN123");

        assertEquals(SettlementOutcome.PAID, settlementOutcome);
        assertEquals(BookingStatus.PAID, booking.getStatus());
        assertTrue(booking.getQrCode().startsWith("QR"));
        assertEquals(26, booking.getQrCode().length());
        verify(seatReservationRepository)
                .markBookedByBookingId(BOOKING_ID, SeatReservationStatus.HELD, SeatReservationStatus.BOOKED);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Ticket>> ticketsCaptor = ArgumentCaptor.forClass(List.class);
        verify(ticketRepository).saveAll(ticketsCaptor.capture());
        List<Ticket> tickets = ticketsCaptor.getValue();
        assertEquals(2, tickets.size());
        assertEquals(new BigDecimal("90000"), tickets.get(0).getPrice());
        assertEquals(new BigDecimal("100000"), tickets.get(1).getPrice());
        assertEquals(SHOWTIME_ID, tickets.get(0).getShowtimeId());
        assertTrue(tickets.get(0).getTicketCode().startsWith("TK"));
        assertTrue(!tickets.get(0).getTicketCode().equals(tickets.get(1).getTicketCode()));
        verify(applicationEventPublisher)
                .publishEvent(new BookingPaidEvent(BOOKING_ID, USER_ID, "BK123", new BigDecimal("215000")));
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(seatStatusBroadcaster).broadcast(SHOWTIME_ID, List.of(
                new SeatStateChange(11L, SeatAvailability.SOLD), new SeatStateChange(12L, SeatAvailability.SOLD)));
    }

    @Test
    void counterSettlementMovesOwnershipToTheCustomerAndRecordsChannelAndStaff() {
        when(seatReservationRepository.findByBookingIdOrderBySeatId(BOOKING_ID)).thenReturn(List.of(
                reservation(11L, SeatReservationStatus.HELD, "90000")));

        SettlementOutcome settlementOutcome = bookingSettlementService.settleCounterBooking(BOOKING_ID, 9L, 3L);

        assertEquals(SettlementOutcome.PAID, settlementOutcome);
        assertEquals(BookingStatus.PAID, booking.getStatus());
        assertEquals(SalesChannel.COUNTER, booking.getSalesChannel());
        assertEquals(3L, booking.getSoldByStaffUserId());
        assertEquals(9L, booking.getUserId());
        verify(applicationEventPublisher)
                .publishEvent(new BookingPaidEvent(BOOKING_ID, 9L, "BK123", new BigDecimal("215000")));
    }

    @Test
    void counterSettlementForWalkInCustomerClearsTheOwnerSoNoPointsOrMailGoToTheStaff() {
        when(seatReservationRepository.findByBookingIdOrderBySeatId(BOOKING_ID)).thenReturn(List.of(
                reservation(11L, SeatReservationStatus.HELD, "90000")));

        bookingSettlementService.settleCounterBooking(BOOKING_ID, null, 3L);

        assertEquals(null, booking.getUserId());
        assertEquals(3L, booking.getSoldByStaffUserId());
        verify(applicationEventPublisher)
                .publishEvent(new BookingPaidEvent(BOOKING_ID, null, "BK123", new BigDecimal("215000")));
    }

    @Test
    void ownedBookingStatusIsEmptyForWalkInBookings() {
        booking.setUserId(null);
        booking.setStatus(BookingStatus.PAID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        assertTrue(bookingSettlementService.findOwnedBookingStatus(BOOKING_ID, USER_ID).isEmpty());
    }

    @Test
    void settlingAnAlreadyPaidBookingDoesNothingSoNoSecondSetOfTicketsOrPointsIsIssued() {
        booking.setStatus(BookingStatus.PAID);

        booking.setOnlinePaymentReference("VN123");
        SettlementOutcome settlementOutcome = bookingSettlementService.settlePaidBooking(BOOKING_ID, PAID_AMOUNT, "VN123");

        assertEquals(SettlementOutcome.ALREADY_PAID, settlementOutcome);
        assertEquals(null, booking.getQrCode());
        verify(ticketRepository, never()).saveAll(any());
        verify(applicationEventPublisher, never()).publishEvent(any(Object.class));
        verify(seatReservationRepository, never()).markBookedByBookingId(any(), any(), any());
    }

    @Test
    void paymentAfterTheBookingExpiredAndSeatsWereFreedNeedsARefundAndIssuesNoTicket() {
        booking.setStatus(BookingStatus.EXPIRED);

        booking.setOnlinePaymentReference("VN123");
        SettlementOutcome settlementOutcome = bookingSettlementService.settlePaidBooking(BOOKING_ID, PAID_AMOUNT, "VN123");

        assertEquals(SettlementOutcome.REFUND_REQUIRED, settlementOutcome);
        assertEquals(BookingStatus.REFUND_REQUIRED, booking.getStatus());
        verify(ticketRepository, never()).saveAll(any());
        verify(applicationEventPublisher).publishEvent(new BookingClosedEvent(BOOKING_ID));
    }

    @Test
    void paymentThatNoLongerMatchesTheOrderAmountNeedsARefundAndIssuesNoTicket() {
        booking.setFinalAmount(new BigDecimal("250000"));

        booking.setOnlinePaymentReference("VN123");
        SettlementOutcome settlementOutcome = bookingSettlementService.settlePaidBooking(BOOKING_ID, PAID_AMOUNT, "VN123");

        assertEquals(SettlementOutcome.REFUND_REQUIRED, settlementOutcome);
        assertEquals(BookingStatus.REFUND_REQUIRED, booking.getStatus());
        verify(ticketRepository, never()).saveAll(any());
        verify(applicationEventPublisher).publishEvent(new BookingClosedEvent(BOOKING_ID));
    }

    @Test
    void payableBookingIsBlockedWhenTheAppliedCodeNoLongerQualifies() {
        when(bookingRepository.findByUserIdAndStatusForUpdate(USER_ID, BookingStatus.PENDING))
                .thenReturn(Optional.of(booking));
        when(seatReservationRepository.findByBookingIdOrderBySeatId(BOOKING_ID))
                .thenReturn(List.of(reservation(11L, SeatReservationStatus.HELD, "215000")));
        when(promotionUsageService.hasActiveUsage(BOOKING_ID)).thenReturn(true);
        when(showtimeQueryService.findShowtimeInfo(SHOWTIME_ID)).thenReturn(Optional.of(new ShowtimeInfoResponse(
                SHOWTIME_ID, 1L, 10L, NOW.plusSeconds(3600), NOW.plusSeconds(10800), new BigDecimal("90000"),
                ShowtimeStatus.ACTIVE)));
        when(promotionUsageService.findApplied(any())).thenReturn(Optional.of(
                new AppliedPromotionResponse("SALE", "Sale", BigDecimal.ZERO,
                        "Mã giảm giá đã ngừng áp dụng", PromotionApplicationMode.CODE)));

        AppException appException = assertThrows(
                AppException.class, () -> bookingSettlementService.requirePayableBooking(USER_ID));

        assertEquals("PROMOTION_NOT_ELIGIBLE", appException.getErrorCode());
    }

    @Test
    void pendingBookingWhoseSeatsDisappearedNeedsARefund() {
        when(seatReservationRepository.findByBookingIdOrderBySeatId(BOOKING_ID)).thenReturn(List.of());

        booking.setOnlinePaymentReference("VN123");
        assertEquals(SettlementOutcome.REFUND_REQUIRED, bookingSettlementService.settlePaidBooking(BOOKING_ID, PAID_AMOUNT, "VN123"));
        assertEquals(BookingStatus.REFUND_REQUIRED, booking.getStatus());
        verify(ticketRepository, never()).saveAll(any());
    }

    @Test
    void refundRequiredStaysRefundRequiredOnRepeatedCallbacks() {
        booking.setStatus(BookingStatus.REFUND_REQUIRED);

        booking.setOnlinePaymentReference("VN123");
        assertEquals(SettlementOutcome.REFUND_REQUIRED, bookingSettlementService.settlePaidBooking(BOOKING_ID, PAID_AMOUNT, "VN123"));
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    void legacyReservationsWithoutAPriceShareTheTicketAmountEvenly() {
        booking.setTotalAmount(new BigDecimal("215000"));
        when(bookingFnbDetailRepository.sumAmountByBookingId(BOOKING_ID)).thenReturn(new BigDecimal("35000"));
        when(seatReservationRepository.findByBookingIdOrderBySeatId(BOOKING_ID)).thenReturn(List.of(
                reservation(11L, SeatReservationStatus.HELD, null), reservation(12L, SeatReservationStatus.HELD, null)));

        booking.setOnlinePaymentReference("VN123");
        bookingSettlementService.settlePaidBooking(BOOKING_ID, PAID_AMOUNT, "VN123");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Ticket>> ticketsCaptor = ArgumentCaptor.forClass(List.class);
        verify(ticketRepository).saveAll(ticketsCaptor.capture());
        assertEquals(new BigDecimal("90000.00"), ticketsCaptor.getValue().get(0).getPrice());
    }

    @Test
    void payableBookingRequiresAnUnexpiredPendingBookingWithHeldSeats() {
        when(bookingRepository.findByUserIdAndStatusForUpdate(USER_ID, BookingStatus.PENDING))
                .thenReturn(Optional.of(booking));
        when(seatReservationRepository.findByBookingIdOrderBySeatId(BOOKING_ID))
                .thenReturn(List.of(reservation(11L, SeatReservationStatus.HELD, "90000")));

        PayableBookingResponse payableBookingResponse = bookingSettlementService.requirePayableBooking(USER_ID);

        assertEquals("BK123", payableBookingResponse.bookingCode());
        assertEquals(new BigDecimal("215000"), payableBookingResponse.finalAmount());

        booking.setExpiresAt(NOW.minusSeconds(1));
        AppException expiredException =
                assertThrows(AppException.class, () -> bookingSettlementService.requirePayableBooking(USER_ID));
        assertEquals("NO_PENDING_BOOKING", expiredException.getErrorCode());
    }

    @Test
    void preparingOnlinePaymentFreezesTheReservedDiscountAndFailedPaymentUnlocksIt() {
        booking.setEnteredPromotionCode("SALE");
        when(showtimeQueryService.findShowtimeInfo(SHOWTIME_ID)).thenReturn(Optional.of(new ShowtimeInfoResponse(
                SHOWTIME_ID, 1L, 10L, NOW.plusSeconds(3600), NOW.plusSeconds(10800), new BigDecimal("90000"),
                ShowtimeStatus.ACTIVE)));
        when(promotionUsageService.reserveBest(any(), eq("SALE"))).thenReturn(Optional.of(
                new AppliedPromotionResponse("FAMILY6_20", "Ưu đãi gia đình", new BigDecimal("43000"), null,
                        PromotionApplicationMode.AUTOMATIC)));

        BigDecimal amount = bookingSettlementService.prepareOnlinePayment(
                BOOKING_ID, "VN123", NOW.plusSeconds(240), new BigDecimal("172000"));

        assertEquals(new BigDecimal("172000"), amount);
        assertEquals(new BigDecimal("43000"), booking.getDiscountAmount());
        assertEquals("VN123", booking.getOnlinePaymentReference());
        bookingSettlementService.releaseFailedOnlinePayment(BOOKING_ID, "OLD");
        verify(promotionUsageService, never()).release(BOOKING_ID);
        bookingSettlementService.releaseFailedOnlinePayment(BOOKING_ID, "VN123");
        verify(promotionUsageService).release(BOOKING_ID);
        assertEquals(null, booking.getOnlinePaymentReference());
        assertEquals("SALE", booking.getEnteredPromotionCode());
        assertEquals(new BigDecimal("215000"), booking.getFinalAmount());
    }

    @Test
    void preparingOnlinePaymentTakesPointsAndFailedPaymentGivesThemBack() {
        booking.setRequestedPoints(5000);
        when(showtimeQueryService.findShowtimeInfo(SHOWTIME_ID)).thenReturn(Optional.of(new ShowtimeInfoResponse(
                SHOWTIME_ID, 1L, 10L, NOW.plusSeconds(3600), NOW.plusSeconds(10800), new BigDecimal("90000"),
                ShowtimeStatus.ACTIVE)));
        when(promotionUsageService.reserveBest(any(), any())).thenReturn(Optional.empty());
        when(loyaltyService.quoteRedemption(USER_ID, new BigDecimal("215000"), 5000))
                .thenReturn(new PointsQuoteResponse(8000, 8000, 5000, new BigDecimal("50000")));

        BigDecimal amount = bookingSettlementService.prepareOnlinePayment(
                BOOKING_ID, "VN123", NOW.plusSeconds(240), new BigDecimal("165000"));

        assertEquals(new BigDecimal("165000"), amount);
        assertEquals(new BigDecimal("50000"), booking.getDiscountAmount());
        assertEquals(5000, booking.getRedeemedPoints());
        verify(loyaltyService).redeemForBooking(USER_ID, BOOKING_ID, 5000);

        bookingSettlementService.releaseFailedOnlinePayment(BOOKING_ID, "VN123");

        verify(loyaltyService).returnRedeemedPoints(BOOKING_ID);
        assertEquals(0, booking.getRedeemedPoints());
        assertEquals(5000, booking.getRequestedPoints());
        assertEquals(new BigDecimal("215000"), booking.getFinalAmount());
    }

    @Test
    void callbackForAnOlderPaymentDoesNotChangeTheNewLockedBooking() {
        booking.setOnlinePaymentReference("NEW");

        SettlementOutcome settlementOutcome = bookingSettlementService.settlePaidBooking(BOOKING_ID, PAID_AMOUNT, "OLD");

        assertEquals(SettlementOutcome.REFUND_REQUIRED, settlementOutcome);
        assertEquals(BookingStatus.PENDING, booking.getStatus());
        assertEquals("NEW", booking.getOnlinePaymentReference());
        verify(applicationEventPublisher, never()).publishEvent(any(Object.class));
    }
}
