package org.atypical.carabassa.core.model.enums;

import org.springframework.data.util.Pair;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

public enum PeriodType {
    DAY, MONTH, YEAR;

    /** The first and the last second of the period that starts on that day, by the time of that zone. */
    public Pair<Instant, Instant> getPeriodDates(LocalDate startDate, ZoneId zone) {
        LocalDate nextStartDate = switch (this) {
            case DAY -> startDate.plusDays(1);
            case MONTH -> startDate.plusMonths(1);
            case YEAR -> startDate.plusYears(1);
        };
        return Pair.of(startDate.atStartOfDay(zone).toInstant(),
                nextStartDate.atStartOfDay(zone).minusSeconds(1).toInstant());
    }
}
