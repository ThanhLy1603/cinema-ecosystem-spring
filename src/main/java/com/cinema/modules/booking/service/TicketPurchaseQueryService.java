package com.cinema.modules.booking.service;

import com.cinema.modules.booking.repository.TicketRepository;
import com.cinema.modules.booking.service.interfaces.ITicketPurchaseQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TicketPurchaseQueryService implements ITicketPurchaseQueryService {

    private final TicketRepository ticketRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean hasPaidTicketForMovie(Long userId, Long movieId) {
        return ticketRepository.existsPaidTicketForMovie(userId, movieId);
    }
}
