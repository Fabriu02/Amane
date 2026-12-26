package com.amane.infrastructure.adapter.out.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.amane.domain.port.out.ClockPort;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class UuidV7GeneratorAdapterTest {

    @Test
    void generatesValidRfc9562Version7AndVariant2Uuids() {
        ClockPort fixedClock = () -> Instant.parse("2026-12-26T22:00:00Z");
        UuidV7GeneratorAdapter generator = new UuidV7GeneratorAdapter(fixedClock);

        Set<UUID> generated = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            UUID id = generator.nextId();
            assertThat(id.version()).isEqualTo(7);
            assertThat(id.variant()).isEqualTo(2);
            generated.add(id);
        }
        assertThat(generated).hasSize(100);
    }

    @Test
    void ordersUuidsChronologicallyByEmbeddedTimestamp() {
        AtomicLong millis = new AtomicLong(1_700_000_000_000L);
        ClockPort advancingClock = () -> Instant.ofEpochMilli(millis.getAndAdd(10));
        UuidV7GeneratorAdapter generator = new UuidV7GeneratorAdapter(advancingClock);

        UUID first = generator.nextId();
        UUID second = generator.nextId();

        assertThat(first.toString()).isLessThan(second.toString());
    }
}
