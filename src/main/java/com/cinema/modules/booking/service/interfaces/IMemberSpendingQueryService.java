package com.cinema.modules.booking.service.interfaces;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface IMemberSpendingQueryService {

    BigDecimal sumPaidAmount(Long userId, Instant from, Instant to);

    List<Long> findPayingUserIds(Instant from, Instant to);
}
