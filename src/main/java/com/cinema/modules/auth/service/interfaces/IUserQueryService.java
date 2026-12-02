package com.cinema.modules.auth.service.interfaces;

import com.cinema.modules.auth.dto.response.CustomerLookupResponse;
import com.cinema.modules.auth.dto.response.UserContactResponse;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

public interface IUserQueryService {

    Optional<UserContactResponse> findContact(Long userId);

    Map<Long, String> findDisplayNames(Collection<Long> userIds);

    Optional<CustomerLookupResponse> findActiveCustomerByKeyword(String keyword);
}
