package com.amane.infrastructure.adapter.out.system;

import com.amane.domain.port.out.ClockPort;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Component;

/**
 * System UTC clock adapter (ADR-004).
 */
@Component
public class UtcClockAdapter implements ClockPort {

    private final Clock clock;

    public UtcClockAdapter() {
        this(Clock.systemUTC());
    }

    public UtcClockAdapter(Clock clock) {
        this.clock = clock;
    }

    @Override
    public Instant nowUtc() {
        return Instant.now(clock);
    }
}
