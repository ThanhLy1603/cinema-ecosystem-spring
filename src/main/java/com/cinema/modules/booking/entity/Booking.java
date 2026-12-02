package com.cinema.modules.booking.entity;

import com.cinema.common.entity.BaseEntity;
import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.booking.enums.SalesChannel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "bookings")
public class Booking extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_code", nullable = false, unique = true, length = 50)
    private String bookingCode;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "cinema_id", nullable = false)
    private Long cinemaId;

    @Column(name = "showtime_id")
    private Long showtimeId;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "discount_amount", precision = 12, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "final_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal finalAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private BookingStatus status = BookingStatus.PENDING;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "entered_promotion_code", length = 50)
    private String enteredPromotionCode;

    @Column(name = "requested_points", nullable = false)
    private int requestedPoints;

    @Column(name = "redeemed_points", nullable = false)
    private int redeemedPoints;

    @Column(name = "points_discount_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal pointsDiscountAmount = BigDecimal.ZERO;

    @Column(name = "online_payment_reference", length = 100)
    private String onlinePaymentReference;

    @Column(name = "online_payment_expires_at")
    private Instant onlinePaymentExpiresAt;

    @Column(name = "qr_code", length = 100)
    private String qrCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "sales_channel", nullable = false, length = 20)
    private SalesChannel salesChannel = SalesChannel.ONLINE;

    @Column(name = "sold_by_staff_user_id")
    private Long soldByStaffUserId;
}
