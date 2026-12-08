package co.edu.univalle.conductores.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.conductores.application.event.EventEnvelope;
import co.edu.univalle.conductores.application.event.OutboxEvent;
import co.edu.univalle.conductores.application.port.out.DriverRepository;
import co.edu.univalle.conductores.application.port.out.OutboxWakeUpPort;
import co.edu.univalle.conductores.domain.Driver;
import co.edu.univalle.conductores.domain.DriverStatus;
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
class OutboxWakeUpDriverRepositoryTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-01T10:00:00-05:00");

    @Mock
    private DriverRepository delegate;

    @Mock
    private OutboxWakeUpPort outboxWakeUp;

    private OutboxWakeUpDriverRepository repository;
    private Driver driver;
    private OutboxEvent event;

    @BeforeEach
    void setUp() {
        repository = new OutboxWakeUpDriverRepository(delegate, outboxWakeUp);
        driver = mock(Driver.class);
        event = OutboxEvent.pending(new EventEnvelope<>(UUID.randomUUID(), "driver_activated_event", NOW,
                "driver", UUID.randomUUID(), Map.of("driver_id", UUID.randomUUID().toString())));
    }

    @Test
    void wakesUpOutboxAfterCreatingADriver() {
        repository.createWithUniquenessAndOutbox(driver, event);

        verify(delegate).createWithUniquenessAndOutbox(driver, event);
        verify(outboxWakeUp).pendingEventsStored();
    }

    @Test
    void wakesUpOutboxAfterUpdatingADriver() {
        repository.updateWithOutbox(driver, event);

        verify(delegate).updateWithOutbox(driver, event);
        verify(outboxWakeUp).pendingEventsStored();
    }

    @Test
    void doesNotWakeUpOutboxWhenTheTransactionFails() {
        doThrow(new IllegalStateException("Firestore unavailable"))
                .when(delegate).createWithUniquenessAndOutbox(driver, event);

        assertThatThrownBy(() -> repository.createWithUniquenessAndOutbox(driver, event))
                .isInstanceOf(IllegalStateException.class);
        verify(outboxWakeUp, never()).pendingEventsStored();
    }

    @Test
    void wakesUpOutboxWhenMedicalReleaseStoresAnEvent() {
        UUID id = UUID.randomUUID();
        when(delegate.releaseMedical(eq(id), eq("ok"), eq(NOW), any())).thenAnswer(invocation -> {
            Function<Driver, OutboxEvent> release = invocation.getArgument(3);
            release.apply(driver);
            return driver;
        });

        Driver result = repository.releaseMedical(id, "ok", NOW, current -> event);

        assertThat(result).isSameAs(driver);
        verify(outboxWakeUp).pendingEventsStored();
    }

    @Test
    void doesNotWakeUpOutboxWhenMedicalReleaseStoresNoEvent() {
        UUID id = UUID.randomUUID();
        when(delegate.releaseMedical(eq(id), eq("ok"), eq(NOW), any())).thenAnswer(invocation -> {
            Function<Driver, OutboxEvent> release = invocation.getArgument(3);
            release.apply(driver);
            return driver;
        });

        repository.releaseMedical(id, "ok", NOW, current -> null);

        verify(outboxWakeUp, never()).pendingEventsStored();
    }

    @Test
    void usesTheLastRunOfARetriedTransaction() {
        UUID id = UUID.randomUUID();
        when(delegate.releaseMedical(eq(id), eq("ok"), eq(NOW), any())).thenAnswer(invocation -> {
            Function<Driver, OutboxEvent> release = invocation.getArgument(3);
            release.apply(driver);
            release.apply(driver);
            return driver;
        });
        boolean[] firstRun = {true};

        repository.releaseMedical(id, "ok", NOW, current -> {
            OutboxEvent result = firstRun[0] ? event : null;
            firstRun[0] = false;
            return result;
        });

        verify(outboxWakeUp, never()).pendingEventsStored();
    }

    @Test
    void readsAndPlainSavesDoNotWakeUpOutbox() {
        UUID id = UUID.randomUUID();

        repository.save(driver);
        repository.findById(id);
        repository.findAll(DriverStatus.ACTIVE, 0, 10);
        repository.findCandidates(DriverStatus.ACTIVE);

        verify(delegate).save(driver);
        verify(delegate).findById(id);
        verify(delegate).findAll(DriverStatus.ACTIVE, 0, 10);
        verify(delegate).findCandidates(DriverStatus.ACTIVE);
        verify(outboxWakeUp, never()).pendingEventsStored();
    }
}
