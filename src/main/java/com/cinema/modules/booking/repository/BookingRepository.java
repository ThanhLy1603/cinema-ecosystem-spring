package com.cinema.modules.booking.repository;

import com.cinema.modules.booking.entity.Booking;
import com.cinema.modules.booking.enums.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    Optional<Booking> findFirstByUserIdAndStatus(Long userId, BookingStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select booking from Booking booking where booking.userId = :userId and booking.status = :status")
    Optional<Booking> findByUserIdAndStatusForUpdate(
            @Param("userId") Long userId, @Param("status") BookingStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select booking from Booking booking where booking.id = :bookingId")
    Optional<Booking> findByIdForUpdate(@Param("bookingId") Long bookingId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select booking from Booking booking where booking.status = :status and booking.expiresAt < :now "
            + "order by booking.id")
    List<Booking> findOverdueForUpdate(@Param("status") BookingStatus status, @Param("now") Instant now);

    @Query("select coalesce(sum(booking.finalAmount), 0) from Booking booking where booking.userId = :userId "
            + "and booking.status = :status and booking.createdAt >= :from and booking.createdAt < :to")
    BigDecimal sumFinalAmount(
            @Param("userId") Long userId,
            @Param("status") BookingStatus status,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("select distinct booking.userId from Booking booking where booking.userId is not null "
            + "and booking.status = :status and booking.createdAt >= :from and booking.createdAt < :to")
    List<Long> findUserIdsWithBookings(
            @Param("status") BookingStatus status, @Param("from") Instant from, @Param("to") Instant to);

    Optional<Booking> findByBookingCode(String bookingCode);

    Optional<Booking> findByQrCode(String qrCode);

    List<Booking> findByUserIdAndStatusInOrderByCreatedAtDesc(Long userId, Collection<BookingStatus> statuses);

    @Query("select booking from Booking booking where booking.cinemaId = :cinemaId and booking.status = :status "
            + "and booking.showtimeId in :showtimeIds and exists (select bookingFnbDetail.id from BookingFnbDetail "
            + "bookingFnbDetail where bookingFnbDetail.bookingId = booking.id "
            + "and bookingFnbDetail.deliveredQuantity < bookingFnbDetail.quantity) "
            + "order by booking.createdAt asc, booking.id asc")
    List<Booking> findWithUndeliveredFnb(
            @Param("cinemaId") Long cinemaId,
            @Param("status") BookingStatus status,
            @Param("showtimeIds") Collection<Long> showtimeIds);

    @Query("select booking from Booking booking where booking.cinemaId = :cinemaId and booking.status = :status "
            + "and booking.showtimeId in :showtimeIds and exists (select ticket.id from Ticket ticket "
            + "where ticket.bookingId = booking.id and ticket.checkedIn = false) "
            + "order by booking.createdAt asc, booking.id asc")
    List<Booking> findWithUncheckedTickets(
            @Param("cinemaId") Long cinemaId,
            @Param("status") BookingStatus status,
            @Param("showtimeIds") Collection<Long> showtimeIds);
}
