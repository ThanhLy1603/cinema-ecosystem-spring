package com.cinema.modules.booking.service.interfaces;

public interface ITicketPurchaseQueryService {

    boolean hasPaidTicketForMovie(Long userId, Long movieId);
}
