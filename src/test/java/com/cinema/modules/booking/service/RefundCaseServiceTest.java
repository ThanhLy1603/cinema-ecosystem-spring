package com.cinema.modules.booking.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.audit.enums.AuditAction;
import com.cinema.modules.audit.service.interfaces.IAuditLogService;
import com.cinema.modules.auth.scope.CinemaScopeResolver;
import com.cinema.modules.auth.service.interfaces.IBranchAccessService;
import com.cinema.modules.auth.service.interfaces.IUserQueryService;
import com.cinema.modules.booking.entity.Booking;
import com.cinema.modules.booking.entity.BookingRefund;
import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.booking.repository.BookingRefundRepository;
import com.cinema.modules.booking.repository.BookingRepository;
import com.cinema.modules.cinema.service.interfaces.ICinemaQueryService;
import com.cinema.modules.payment.dto.response.RefundedPaymentResponse;
import com.cinema.modules.payment.enums.PaymentMethod;
import com.cinema.modules.payment.service.interfaces.IPaymentRefundService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefundCaseServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T04:00:00Z");
    private static final Long MANAGER_USER_ID = 8L;
    private static final Long CINEMA_ID = 1L;
    private static final Long BOOKING_ID = 100L;
    private static final Long PAYMENT_ID = 55L;
    private static final BigDecimal AMOUNT = new BigDecimal("180000");

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private BookingRefundRepository bookingRefundRepository;

    @Mock
    private IPaymentRefundService paymentRefundService;

    @Mock
    private IBranchAccessService branchAccessService;

    @Mock
    private CinemaScopeResolver cinemaScopeResolver;

    @Mock
    private ICinemaQueryService cinemaQueryService;

    @Mock
    private IUserQueryService userQueryService;

    @Mock
    private IAuditLogService auditLogService;

    private RefundCaseService refundCaseService;
    private Booking booking;

    @BeforeEach
    void setUp() {
        refundCaseService = new RefundCaseService(
                bookingRepository,
                bookingRefundRepository,
                paymentRefundService,
                branchAccessService,
                cinemaScopeResolver,
                cinemaQueryService,
                userQueryService,
                auditLogService,
                Clock.fixed(NOW, ZoneOffset.UTC));
        booking = new Booking();
        booking.setId(BOOKING_ID);
        booking.setBookingCode("BK123");
        booking.setCinemaId(CINEMA_ID);
    }

    private void givenBooking(BookingStatus bookingStatus) {
        booking.setStatus(bookingStatus);
        when(paymentRefundService.findRefundCaseBookingId(PAYMENT_ID)).thenReturn(Optional.of(BOOKING_ID));
        when(bookingRepository.findByIdForUpdate(BOOKING_ID)).thenReturn(Optional.of(booking));
    }

    private void givenRefundAccepted(boolean bookingOwesRefund) {
        when(paymentRefundService.completeRefundCase(PAYMENT_ID, MANAGER_USER_ID, "Đã chuyển khoản", bookingOwesRefund))
                .thenReturn(new RefundedPaymentResponse(PaymentMethod.VNPAY, AMOUNT));
    }

    @Test
    void closesBookingWhenLastPaymentOfRefundRequiredBookingIsReturned() {
        givenBooking(BookingStatus.REFUND_REQUIRED);
        givenRefundAccepted(true);
        when(paymentRefundService.hasSuccessfulPayment(BOOKING_ID)).thenReturn(false);
        when(bookingRefundRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.empty());
        when(paymentRefundService.sumRefundedCases(BOOKING_ID)).thenReturn(AMOUNT);

        refundCaseService.completeRefundCase(MANAGER_USER_ID, PAYMENT_ID, "Đã chuyển khoản");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.REFUNDED);
        ArgumentCaptor<BookingRefund> bookingRefundCaptor = ArgumentCaptor.forClass(BookingRefund.class);
        verify(bookingRefundRepository).save(bookingRefundCaptor.capture());
        assertThat(bookingRefundCaptor.getValue().getAmount()).isEqualByComparingTo(AMOUNT);
        assertThat(bookingRefundCaptor.getValue().getRefundedByUserId()).isEqualTo(MANAGER_USER_ID);
        verify(auditLogService).record(eq(MANAGER_USER_ID), eq(CINEMA_ID), eq(AuditAction.REFUND_TRANSACTION),
                eq("BOOKING"), eq("BK123"), any());
    }

    @Test
    void keepsBookingAwaitingRefundWhileAnotherPaymentIsOutstanding() {
        givenBooking(BookingStatus.REFUND_REQUIRED);
        givenRefundAccepted(true);
        when(paymentRefundService.hasSuccessfulPayment(BOOKING_ID)).thenReturn(true);

        refundCaseService.completeRefundCase(MANAGER_USER_ID, PAYMENT_ID, "Đã chuyển khoản");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.REFUND_REQUIRED);
        verify(bookingRefundRepository, never()).save(any());
    }

    @Test
    void leavesPaidBookingUntouchedWhenReturningDuplicatePayment() {
        givenBooking(BookingStatus.PAID);
        givenRefundAccepted(false);

        refundCaseService.completeRefundCase(MANAGER_USER_ID, PAYMENT_ID, "Đã chuyển khoản");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PAID);
        verify(bookingRefundRepository, never()).save(any());
    }

    @Test
    void rejectsManagerOutsideTheBranch() {
        givenBooking(BookingStatus.REFUND_REQUIRED);
        doThrow(new AppException("Không có quyền", HttpStatus.FORBIDDEN, "BRANCH_FORBIDDEN"))
                .when(branchAccessService).assertCanAccessCinema(MANAGER_USER_ID, CINEMA_ID);

        assertThatThrownBy(() -> refundCaseService.completeRefundCase(MANAGER_USER_ID, PAYMENT_ID, "Đã chuyển khoản"))
                .isInstanceOf(AppException.class);
        verify(paymentRefundService, never()).completeRefundCase(any(), any(), any(), eq(true));
    }
}
