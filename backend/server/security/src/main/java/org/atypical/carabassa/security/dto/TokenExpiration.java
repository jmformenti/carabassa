package org.atypical.carabassa.security.dto;

import java.time.Duration;
import java.time.Instant;

/** How long a personal token works. */
public enum TokenExpiration {

    DAYS_30(Duration.ofDays(30)),
    DAYS_90(Duration.ofDays(90)),
    YEAR_1(Duration.ofDays(365)),
    NEVER(null);

    private final Duration duration;

    TokenExpiration(Duration duration) {
        this.duration = duration;
    }

    /** When a token created at that moment stops working, or null if it never does. */
    public Instant from(Instant creation) {
        return duration == null ? null : creation.plus(duration);
    }

}
