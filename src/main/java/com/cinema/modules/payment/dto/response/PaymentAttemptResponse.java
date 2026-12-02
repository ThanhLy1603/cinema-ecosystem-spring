package com.cinema.modules.payment.dto.response;

import com.cinema.modules.payment.enums.PaymentStatus;

import java.math.BigDecimal;

public record PaymentAttemptResponse(Long bookingId, BigDecimal amount, PaymentStatus status) {
}
