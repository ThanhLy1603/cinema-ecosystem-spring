package com.cinema.modules.booking.service.interfaces;

import com.cinema.common.response.PageResponse;
import com.cinema.modules.booking.dto.response.RefundCaseResponse;

public interface IRefundCaseService {

    PageResponse<RefundCaseResponse> findRefundCases(
            Long managerUserId, Long cinemaId, boolean resolved, String keyword, int page, int size);

    void completeRefundCase(Long managerUserId, Long paymentId, String reason);
}
