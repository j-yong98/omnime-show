package com.jaeychoi.omnime.domain.assistant.tool;

import java.time.DayOfWeek;
import java.util.Optional;
import java.util.Set;

public record TurnDevice(Optional<Settings> settings) {
    public TurnDevice {
        settings = settings == null ? Optional.empty() : settings;
    }

    public record Settings(
            String themeId,
            int textStep,
            DayOfWeek weekStart,
            Set<DayOfWeek> coloredWeekends,
            boolean holidaysVisible,
            boolean timezoneFollowsDevice) {
        public Settings {
            coloredWeekends = coloredWeekends == null ? Set.of() : Set.copyOf(coloredWeekends);
        }
    }
}
