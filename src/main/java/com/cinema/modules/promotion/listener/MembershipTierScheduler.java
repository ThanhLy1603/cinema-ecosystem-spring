package com.cinema.modules.promotion.listener;

import com.cinema.modules.promotion.service.interfaces.IMembershipTierService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MembershipTierScheduler {

    private final IMembershipTierService membershipTierService;

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "${app.membership.refresh-cron:0 15 0 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void refreshMembershipTiers() {
        membershipTierService.findMembersToReview().forEach(this::refreshSafely);
    }

    private void refreshSafely(Long userId) {
        try {
            membershipTierService.refreshTier(userId);
        } catch (RuntimeException runtimeException) {
            log.error("Không cập nhật được hạng của người dùng {}", userId, runtimeException);
        }
    }
}
