package com.cinema.modules.cinema.service.interfaces;

import com.cinema.modules.cinema.dto.request.SeatTypeSurchargeRequest;
import com.cinema.modules.cinema.dto.response.SeatTypeResponse;

public interface ISeatTypeAdminService {

    SeatTypeResponse updateSurcharge(Long seatTypeId, SeatTypeSurchargeRequest seatTypeSurchargeRequest);
}
