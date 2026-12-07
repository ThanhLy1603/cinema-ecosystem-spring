package com.cinema.modules.booking.enums;

import java.util.Arrays;
import java.util.Locale;

public enum SeatZonePreference {
    CENTER("Giữa rạp"),
    FRONT("Gần màn hình"),
    BACK("Hàng phía sau"),
    AISLE("Cạnh lối đi");

    private final String label;

    SeatZonePreference(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static SeatZonePreference fromText(String text) {
        if (text == null || text.isBlank()) {
            return CENTER;
        }
        String normalizedText = text.strip().toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(seatZonePreference -> seatZonePreference.name().equals(normalizedText))
                .findFirst()
                .orElse(CENTER);
    }
}
