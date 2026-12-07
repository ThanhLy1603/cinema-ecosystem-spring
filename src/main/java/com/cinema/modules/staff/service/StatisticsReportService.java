package com.cinema.modules.staff.service;

import com.cinema.common.exception.AppException;
import com.cinema.common.time.VietnamTime;
import com.cinema.modules.auth.scope.CinemaScope;
import com.cinema.modules.auth.scope.CinemaScopeResolver;
import com.cinema.modules.staff.dto.response.StatisticsReportResponse;
import com.cinema.modules.staff.dto.response.StatisticsReportResponse.CinemaStatistics;
import com.cinema.modules.staff.dto.response.StatisticsReportResponse.DailySales;
import com.cinema.modules.staff.dto.response.StatisticsReportResponse.MovieStatistics;
import com.cinema.modules.staff.dto.response.StatisticsReportResponse.Totals;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class StatisticsReportService {

    private static final String SCOPED_CINEMAS = "select id, name, not is_deleted and status = 'ACTIVE' as active from cinemas";

    private static final String SALES_SQL = """
            with scoped_cinemas as (%s),
            receipts as (
                select p.id, p.booking_id, b.cinema_id, b.status as booking_status, p.status, p.response_data,
                       p.paid_at, p.amount
                from payments p
                join bookings b on b.id = p.booking_id
                join scoped_cinemas c on c.id = b.cinema_id
                where p.status in ('SUCCESS', 'REFUNDED') and p.paid_at >= :start and p.paid_at < :end
            ), movements as (
                select cinema_id, paid_at as occurred_at, amount as received, 0 as refunded, 0 as tickets_sold
                from receipts
                union all
                select f.cinema_id, f.created_at, f.total_amount, 0, 0
                from counter_fnb_orders f join scoped_cinemas c on c.id = f.cinema_id
                where f.created_at >= :start and f.created_at < :end
                union all
                select b.cinema_id, p.refunded_at, 0, p.amount, 0
                from payments p
                join bookings b on b.id = p.booking_id
                join scoped_cinemas c on c.id = b.cinema_id
                where p.status = 'REFUNDED' and p.refunded_at >= :start and p.refunded_at < :end
                union all
                -- A refund case can also write a booking-level summary. Count that row only for a separate
                -- direct booking refund or where the individual transactions have no refund timestamp.
                select b.cinema_id, r.created_at, 0, r.amount, 0
                from booking_refunds r
                join bookings b on b.id = r.booking_id
                join scoped_cinemas c on c.id = b.cinema_id
                where r.created_at >= :start and r.created_at < :end
                  and (
                      not exists (select 1 from payments p where p.booking_id = b.id
                          and p.status = 'REFUNDED' and p.refunded_at is not null)
                      or exists (select 1 from payments p where p.booking_id = b.id
                          and p.status = 'REFUNDED' and p.refunded_at is null
                          and p.response_data ->> 'refundRequired' is distinct from 'true')
                  )
                union all
                select r.cinema_id, r.paid_at, 0, 0, count(t.id)
                from receipts r join tickets t on t.booking_id = r.booking_id
                where r.booking_status = 'PAID' and r.status = 'SUCCESS'
                  and r.response_data ->> 'refundRequired' is distinct from 'true'
                  and not exists (
                      select 1 from payments p where p.booking_id = r.booking_id and p.status = 'SUCCESS'
                        and p.response_data ->> 'refundRequired' is distinct from 'true'
                        and (p.paid_at, p.id) < (r.paid_at, r.id)
                  )
                group by r.cinema_id, r.paid_at
            )
            select cinema_id, cast(occurred_at at time zone 'Asia/Ho_Chi_Minh' as date) as sales_date,
                   sum(received) as received, sum(refunded) as refunded, sum(tickets_sold) as tickets_sold
            from movements
            group by cinema_id, sales_date
            order by sales_date
            """;

    private static final String SCREENINGS_SQL = """
            with scoped_cinemas as (%s),
            screenings as (
                select s.id, s.movie_id, s.hall_id, h.cinema_id, s.start_time >= :currentStart as current_period
                from showtimes s
                join halls h on h.id = s.hall_id
                join scoped_cinemas c on c.id = h.cinema_id
                where s.status = 'ACTIVE' and s.start_time >= :start and s.start_time < :end
                  and s.end_time <= :now
            ), capacities as (
                select seat.hall_id, count(*) as active_seats
                from seats seat
                join (select distinct hall_id from screenings) h on h.hall_id = seat.hall_id
                where seat.status = 'ACTIVE' and not seat.is_deleted
                group by seat.hall_id
            ), occupied as (
                select s.id as showtime_id, count(*) as occupied_seats,
                       count(*) filter (where seat.status <> 'ACTIVE' or seat.is_deleted) as sold_inactive_seats
                from screenings s
                join tickets t on t.showtime_id = s.id
                join bookings b on b.id = t.booking_id and b.status = 'PAID'
                join seats seat on seat.id = t.seat_id
                group by s.id
            )
            select s.current_period, s.cinema_id, m.id as movie_id, m.title as movie_title,
                   count(*) as showtimes, coalesce(sum(o.occupied_seats), 0) as occupied_seats,
                   sum(coalesce(c.active_seats, 0) + coalesce(o.sold_inactive_seats, 0)) as sellable_seats
            from screenings s
            join movies m on m.id = s.movie_id
            left join capacities c on c.hall_id = s.hall_id
            left join occupied o on o.showtime_id = s.id
            group by s.current_period, s.cinema_id, m.id
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final CinemaScopeResolver cinemaScopeResolver;
    private final Clock clock;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public StatisticsReportResponse summarize(Long userId, Long cinemaId, LocalDate from, LocalDate to) {
        if (to.isBefore(from) || to.isAfter(LocalDate.now(clock.withZone(VietnamTime.ZONE)))) {
            throw new AppException("Khoảng ngày thống kê không hợp lệ", HttpStatus.BAD_REQUEST, "INVALID_REPORT_RANGE");
        }

        LocalDate previousFrom = from.minusDays(ChronoUnit.DAYS.between(from, to) + 1);
        LocalDate previousTo = from.minusDays(1);
        CinemaScope scope = cinemaScopeResolver.resolve(userId, cinemaId);
        Metrics current = new Metrics();
        Metrics previous = new Metrics();
        if (scope.isEmpty()) {
            return new StatisticsReportResponse(previousFrom, previousTo, current.totals(), previous.totals(),
                    List.of(), List.of(), List.of());
        }

        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("start", Timestamp.from(VietnamTime.startOfDay(previousFrom)))
                .addValue("currentStart", Timestamp.from(VietnamTime.startOfDay(from)))
                .addValue("end", Timestamp.from(VietnamTime.startOfNextDay(to)))
                .addValue("now", Timestamp.from(clock.instant()));
        String scopedCinemas = SCOPED_CINEMAS;
        if (!scope.allCinemas()) {
            scopedCinemas += " where id in (:cinemaIds)";
            parameters.addValue("cinemaIds", scope.cinemaIds());
        }

        Map<Long, CinemaRow> cinemas = new HashMap<>();
        jdbcTemplate.query(scopedCinemas, parameters, result -> {
            cinemas.put(result.getLong("id"), new CinemaRow(
                    result.getString("name"), result.getBoolean("active"), new Metrics()));
        });
        Map<LocalDate, Metrics> daily = new TreeMap<>();
        jdbcTemplate.query(SALES_SQL.formatted(scopedCinemas), parameters, result -> {
            LocalDate date = result.getObject("sales_date", LocalDate.class);
            BigDecimal received = result.getBigDecimal("received");
            BigDecimal refunded = result.getBigDecimal("refunded");
            long tickets = result.getLong("tickets_sold");
            if (date.isBefore(from)) {
                previous.addSales(received, refunded, tickets);
            } else {
                current.addSales(received, refunded, tickets);
                cinemas.get(result.getLong("cinema_id")).metrics().addSales(received, refunded, tickets);
                daily.computeIfAbsent(date, key -> new Metrics()).addSales(received, refunded, tickets);
            }
        });

        Map<Long, MovieRow> movies = new HashMap<>();
        jdbcTemplate.query(SCREENINGS_SQL.formatted(scopedCinemas), parameters, result -> {
            long showtimes = result.getLong("showtimes");
            long occupied = result.getLong("occupied_seats");
            long capacity = result.getLong("sellable_seats");
            if (result.getBoolean("current_period")) {
                String title = result.getString("movie_title");
                current.addScreenings(showtimes, occupied, capacity);
                cinemas.get(result.getLong("cinema_id")).metrics().addScreenings(showtimes, occupied, capacity);
                movies.computeIfAbsent(result.getLong("movie_id"), key -> new MovieRow(title, new Metrics()))
                        .metrics().addScreenings(showtimes, occupied, capacity);
            } else {
                previous.addScreenings(showtimes, occupied, capacity);
            }
        });

        List<DailySales> dailySales = daily.entrySet().stream()
                .map(entry -> new DailySales(entry.getKey(), entry.getValue().received,
                        entry.getValue().refunded, entry.getValue().tickets))
                .toList();
        List<CinemaStatistics> cinemaStatistics = cinemas.entrySet().stream()
                .filter(entry -> entry.getValue().active() || entry.getValue().metrics().hasActivity())
                .map(entry -> new CinemaStatistics(entry.getKey(), entry.getValue().name(),
                        entry.getValue().metrics().totals()))
                .sorted(Comparator.comparing((CinemaStatistics cinema) -> cinema.totals().netAmount()).reversed()
                        .thenComparing(CinemaStatistics::cinemaName).thenComparingLong(CinemaStatistics::cinemaId))
                .toList();
        List<MovieStatistics> movieStatistics = movies.entrySet().stream()
                .map(entry -> entry.getValue().toStatistics(entry.getKey()))
                .sorted(Comparator.comparingLong(MovieStatistics::occupiedSeats).reversed()
                        .thenComparing(MovieStatistics::movieTitle).thenComparingLong(MovieStatistics::movieId))
                .toList();
        return new StatisticsReportResponse(previousFrom, previousTo, current.totals(), previous.totals(),
                dailySales, cinemaStatistics, movieStatistics);
    }

    private record CinemaRow(String name, boolean active, Metrics metrics) {}

    private record MovieRow(String title, Metrics metrics) {
        MovieStatistics toStatistics(long id) {
            return new MovieStatistics(id, title, metrics.showtimes, metrics.occupied, metrics.capacity);
        }
    }

    private static final class Metrics {
        private BigDecimal received = BigDecimal.ZERO;
        private BigDecimal refunded = BigDecimal.ZERO;
        private long tickets;
        private long showtimes;
        private long occupied;
        private long capacity;

        void addSales(BigDecimal received, BigDecimal refunded, long tickets) {
            this.received = this.received.add(received);
            this.refunded = this.refunded.add(refunded);
            this.tickets += tickets;
        }

        void addScreenings(long showtimes, long occupied, long capacity) {
            this.showtimes += showtimes;
            this.occupied += occupied;
            this.capacity += capacity;
        }

        boolean hasActivity() {
            return received.signum() != 0 || refunded.signum() != 0 || tickets != 0 || showtimes != 0;
        }

        Totals totals() {
            return new Totals(received, refunded, received.subtract(refunded), tickets, showtimes, occupied, capacity);
        }
    }
}
