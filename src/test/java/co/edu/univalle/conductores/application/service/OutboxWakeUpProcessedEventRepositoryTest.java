package co.edu.univalle.conductores.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.conductores.application.event.EventEnvelope;
import co.edu.univalle.conductores.application.event.OutboxEvent;
import co.edu.univalle.conductores.application.port.out.OutboxWakeUpPort;
import co.edu.univalle.conductores.application.port.out.ProcessedEventRepositoryPort;
import co.edu.univalle.conductores.domain.Driver;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OutboxWakeUpProcessedEventRepositoryTest {

    private static final Instant PROCESSED_AT = Instant.parse("2026-12-01T15:00:00Z");
    private static final String TYPE = "severe_incident_reported_event";

    @Mock
    private ProcessedEventRepositoryPort delegate;

    @Mock
    private OutboxWakeUpPort outboxWakeUp;

    private OutboxWakeUpProcessedEventRepository repository;
    private final UUID eventId = UUID.randomUUID();
    private final UUID driverId = UUID.randomUUID();
    private OutboxEvent event;

    @BeforeEach
    void setUp() {
        repository = new OutboxWakeUpProcessedEventRepository(delegate, outboxWakeUp);
        event = OutboxEvent.pending(new EventEnvelope<>(UUID.randomUUID(), "driver_blocked_event",
                OffsetDateTime.parse("2026-12-01T10:00:00-05:00"), "driver", UUID.randomUUID(),
                Map.of("driver_id", driverId.toString())));
    }

    @Test
    void wakesUpOutboxWhenTheEventIsAppliedAndStoresAnOutboxEvent() {
        stubApplyOnce(true);

        boolean applied = repository.applyOnce(eventId, TYPE, driverId, PROCESSED_AT, driver -> event);

        assertThat(applied).isTrue();
        verify(outboxWakeUp).pendingEventsStored();
    }

    @Test
    void doesNotWakeUpOutboxWhenTheChangeStoresNoEvent() {
        stubApplyOnce(true);

        repository.applyOnce(eventId, TYPE, driverId, PROCESSED_AT, driver -> null);

        verify(outboxWakeUp, never()).pendingEventsStored();
    }

    @Test
    void doesNotWakeUpOutboxForDuplicates() {
        when(delegate.applyOnce(eq(eventId), eq(TYPE), eq(driverId), eq(PROCESSED_AT), any())).thenReturn(false);

        boolean applied = repository.applyOnce(eventId, TYPE, driverId, PROCESSED_AT, driver -> event);

        assertThat(applied).isFalse();
        verify(outboxWakeUp, never()).pendingEventsStored();
    }

    private void stubApplyOnce(boolean applied) {
        when(delegate.applyOnce(eq(eventId), eq(TYPE), eq(driverId), eq(PROCESSED_AT), any()))
                .thenAnswer(invocation -> {
                    Function<Driver, OutboxEvent> change = invocation.getArgument(4);
                    change.apply(mock(Driver.class));
                    return applied;
                });
    }
}
