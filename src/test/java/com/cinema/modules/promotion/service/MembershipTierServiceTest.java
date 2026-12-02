package com.cinema.modules.promotion.service;

import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.auth.service.interfaces.IUserLoyaltyService;
import com.cinema.modules.booking.service.interfaces.IMemberSpendingQueryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MembershipTierServiceTest {

    private static final Long USER_ID = 5L;
    private static final Instant START_OF_2025 = Instant.parse("2024-12-31T17:00:00Z");
    private static final Instant START_OF_2026 = Instant.parse("2025-12-31T17:00:00Z");
    private static final Instant START_OF_2027 = Instant.parse("2026-12-31T17:00:00Z");
    private static final Instant START_OF_2028 = Instant.parse("2027-12-31T17:00:00Z");

    @Mock
    private IUserLoyaltyService userLoyaltyService;

    @Mock
    private IMemberSpendingQueryService memberSpendingQueryService;

    private MembershipTierService serviceAt(String instant) {
        return new MembershipTierService(
                userLoyaltyService, memberSpendingQueryService, Clock.fixed(Instant.parse(instant), ZoneOffset.UTC));
    }

    private void givenSpending(Instant from, Instant to, String amount) {
        when(memberSpendingQueryService.sumPaidAmount(USER_ID, from, to)).thenReturn(new BigDecimal(amount));
    }

    @ParameterizedTest
    @CsvSource({
        "0, STAR",
        "1999999, STAR",
        "2000000, GOLD",
        "4999999, GOLD",
        "5000000, DIAMOND"
    })
    void picksTierFromSpendingThisYear(String amount, MembershipTier expectedMembershipTier) {
        when(userLoyaltyService.lockMember(USER_ID)).thenReturn(true);
        givenSpending(START_OF_2026, START_OF_2027, amount);
        givenSpending(START_OF_2025, START_OF_2026, "0");

        serviceAt("2026-11-30T04:00:00Z").refreshTier(USER_ID);

        verify(userLoyaltyService).updateMembershipTier(USER_ID, expectedMembershipTier);
    }

    @Test
    void keepsTierThroughTheFollowingYearStartingAtVietnamMidnight() {
        when(userLoyaltyService.lockMember(USER_ID)).thenReturn(true);
        givenSpending(START_OF_2027, START_OF_2028, "0");
        givenSpending(START_OF_2026, START_OF_2027, "2500000");

        serviceAt("2026-12-31T17:00:00Z").refreshTier(USER_ID);

        verify(userLoyaltyService).updateMembershipTier(USER_ID, MembershipTier.GOLD);
    }

    @Test
    void locksMemberBeforeAddingUpSpending() {
        when(userLoyaltyService.lockMember(USER_ID)).thenReturn(true);
        when(memberSpendingQueryService.sumPaidAmount(eq(USER_ID), any(), any())).thenReturn(BigDecimal.ZERO);

        serviceAt("2026-11-30T04:00:00Z").refreshTier(USER_ID);

        InOrder inOrder = inOrder(userLoyaltyService, memberSpendingQueryService);
        inOrder.verify(userLoyaltyService).lockMember(USER_ID);
        inOrder.verify(memberSpendingQueryService).sumPaidAmount(USER_ID, START_OF_2026, START_OF_2027);
    }

    @Test
    void ignoresUnknownMember() {
        when(userLoyaltyService.lockMember(USER_ID)).thenReturn(false);

        serviceAt("2026-11-30T04:00:00Z").refreshTier(USER_ID);

        verify(userLoyaltyService, never()).updateMembershipTier(any(), any());
    }

    @Test
    void reviewsUpgradedMembersAndRecentPayersOnce() {
        when(userLoyaltyService.findUpgradedMemberIds()).thenReturn(List.of(1L, 2L));
        when(memberSpendingQueryService.findPayingUserIds(START_OF_2025, START_OF_2027)).thenReturn(List.of(2L, 3L));

        assertThat(serviceAt("2026-11-30T04:00:00Z").findMembersToReview()).containsExactlyInAnyOrder(1L, 2L, 3L);
    }
}
