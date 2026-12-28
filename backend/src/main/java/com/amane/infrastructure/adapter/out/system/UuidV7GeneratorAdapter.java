package com.amane.infrastructure.adapter.out.system;

import com.amane.domain.port.out.ClockPort;
import com.amane.domain.port.out.IdGeneratorPort;
import java.security.SecureRandom;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * RFC 9562 UUIDv7 generator adapter (time-ordered, provider-agnostic internal IDs — ADR-002).
 */
@Component
public class UuidV7GeneratorAdapter implements IdGeneratorPort {

    private final ClockPort clockPort;
    private final SecureRandom secureRandom;

    @Autowired
    public UuidV7GeneratorAdapter(ClockPort clockPort) {
        this(clockPort, new SecureRandom());
    }

    UuidV7GeneratorAdapter(ClockPort clockPort, SecureRandom secureRandom) {
        this.clockPort = clockPort;
        this.secureRandom = secureRandom;
    }

    @Override
    public UUID nextId() {
        long epochMillis = clockPort.nowUtc().toEpochMilli();
        byte[] randomBytes = new byte[10];
        secureRandom.nextBytes(randomBytes);

        long msb = (epochMillis & 0xFFFFFFFFFFFFL) << 16;
        msb |= 0x7000L; // Version 7
        msb |= ((randomBytes[0] & 0x0FL) << 8) | (randomBytes[1] & 0xFFL);

        long lsb = 0L;
        for (int i = 2; i < 10; i++) {
            lsb = (lsb << 8) | (randomBytes[i] & 0xFFL);
        }
        lsb &= 0x3FFFFFFFFFFFFFFFL;
        lsb |= 0x8000000000000000L; // Variant RFC 4122 / 9562 (10xx)

        return new UUID(msb, lsb);
    }
}
