package com.cinema.modules.booking.repository;

import com.cinema.modules.booking.entity.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface TicketRepository extends JpaRepository<Ticket, Long> {

    List<Ticket> findByBookingIdOrderBySeatIdAsc(Long bookingId);

    List<Ticket> findByBookingIdInOrderBySeatIdAsc(Collection<Long> bookingIds);

    @Query(value = """
            select exists (
                select 1 from bookings booking
                join tickets ticket on ticket.booking_id = booking.id
                join showtimes showtime on showtime.id = ticket.showtime_id
                where booking.user_id = :userId and booking.status = 'PAID' and showtime.movie_id = :movieId
            )
            """, nativeQuery = true)
    boolean existsPaidTicketForMovie(@Param("userId") Long userId, @Param("movieId") Long movieId);

    @Query("select ticket.showtimeId, count(ticket), sum(case when ticket.checkedIn = true then 1 else 0 end) "
            + "from Ticket ticket where ticket.showtimeId in :showtimeIds group by ticket.showtimeId")
    List<Object[]> countByShowtimeIds(@Param("showtimeIds") Collection<Long> showtimeIds);

    @Modifying
    @Query("delete from Ticket ticket where ticket.bookingId = :bookingId")
    int deleteByBookingId(@Param("bookingId") Long bookingId);
}
