package com.cinema.modules.ai.tool;

import com.cinema.common.util.BusinessZone;
import org.springframework.ai.chat.model.ToolContext;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

public final class AiToolSupport {

    public static final String SESSION_KEY = "aiToolSession";
    public static final String USER_ID_KEY = "userId";
    static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    private AiToolSupport() {
    }

    public static ToolContext toolContext(AiToolSession aiToolSession, Long userId) {
        Map<String, Object> context = new HashMap<>();
        context.put(SESSION_KEY, aiToolSession);
        if (userId != null) {
            context.put(USER_ID_KEY, userId);
        }
        return new ToolContext(context);
    }

    static AiToolSession session(ToolContext toolContext) {
        Object aiToolSession = toolContext == null ? null : toolContext.getContext().get(SESSION_KEY);
        return aiToolSession instanceof AiToolSession foundAiToolSession ? foundAiToolSession : new AiToolSession();
    }

    static Long userId(ToolContext toolContext) {
        Object userId = toolContext == null ? null : toolContext.getContext().get(USER_ID_KEY);
        return userId instanceof Long foundUserId ? foundUserId : null;
    }

    static String formatStart(Instant startTime) {
        return BusinessZone.toLocalTime(startTime).format(TIME_FORMATTER) + " ngày "
                + BusinessZone.toLocalDate(startTime).format(DATE_FORMATTER);
    }
}
