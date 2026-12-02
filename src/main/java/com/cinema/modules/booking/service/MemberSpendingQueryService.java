package com.cinema.modules.booking.service;

import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.booking.repository.BookingRepository;
import com.cinema.modules.booking.service.interfaces.IMemberSpendingQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MemberSpendingQueryService implements IMemberSpendingQueryService {

    private final BookingRepository bookingRepository;

    @Transactional(readOnly = true)
    @Override
    public BigDecimal sumPaidAmount(Long userId, Instant from, Instant to) {
        return bookingRepository.sumFinalAmount(userId, BookingStatus.PAID, from, to);
    }

    @Transactional(readOnly = true)
    @Override
    public List<Long> findPayingUserIds(Instant from, Instant to) {
        return bookingRepository.findUserIdsWithBookings(BookingStatus.PAID, from, to);
    }
}
