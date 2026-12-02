package com.cinema.modules.payment.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.payment.entity.Payment;
import com.cinema.modules.payment.enums.PaymentMethod;
import com.cinema.modules.payment.enums.PaymentStatus;
import com.cinema.modules.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentRefundServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T04:00:00Z");

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    private PaymentRefundService paymentRefundService;

    @BeforeEach
    void setUp() {
        paymentRefundService = new PaymentRefundService(
                paymentRepository, namedParameterJdbcTemplate, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private Payment payment(Long paymentId, PaymentStatus paymentStatus, boolean refundRequired) {
        Payment payment = new Payment();
        payment.setId(paymentId);
        payment.setBookingId(100L);
        payment.setPaymentMethod(PaymentMethod.VNPAY);
        payment.setAmount(new BigDecimal("180000"));
        payment.setStatus(paymentStatus);
        if (refundRequired) {
            payment.setResponseData(Map.of(Payment.REFUND_REQUIRED_KEY, "true"));
        }
        return payment;
    }

    @Test
    void bookingRefundSkipsDuplicatePaymentWaitingForRefund() {
        Payment duplicatePayment = payment(2L, PaymentStatus.SUCCESS, true);
        Payment ticketPayment = payment(1L, PaymentStatus.SUCCESS, false);
        when(paymentRepository.findByBookingIdAndStatusOrderByIdDesc(100L, PaymentStatus.SUCCESS))
                .thenReturn(List.of(duplicatePayment, ticketPayment));

        paymentRefundService.markBookingPaymentRefunded(100L);

        assertThat(ticketPayment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(duplicatePayment.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
    }

    @Test
    void recordsWhoReturnedTheMoney() {
        Payment payment = payment(1L, PaymentStatus.SUCCESS, true);
        when(paymentRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(payment));

        paymentRefundService.completeRefundCase(1L, 8L, "Đã chuyển khoản", false);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payment.getRefundedAt()).isEqualTo(NOW);
        assertThat(payment.getRefundedByUserId()).isEqualTo(8L);
        assertThat(payment.getRefundReason()).isEqualTo("Đã chuyển khoản");
    }

    @Test
    void rejectsSecondRefundOfTheSamePayment() {
        Payment payment = payment(1L, PaymentStatus.REFUNDED, true);
        when(paymentRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> paymentRefundService.completeRefundCase(1L, 8L, "Lần hai", true))
                .isInstanceOf(AppException.class);
        verify(paymentRepository, never()).saveAndFlush(payment);
    }

    @Test
    void rejectsPaymentThatIssuedTickets() {
        Payment payment = payment(1L, PaymentStatus.SUCCESS, false);
        when(paymentRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> paymentRefundService.completeRefundCase(1L, 8L, "Nhầm", false))
                .isInstanceOf(AppException.class);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
    }
}
