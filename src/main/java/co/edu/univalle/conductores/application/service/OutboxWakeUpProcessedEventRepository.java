package co.edu.univalle.conductores.application.service;

import co.edu.univalle.conductores.application.event.OutboxEvent;
import co.edu.univalle.conductores.application.port.out.OutboxWakeUpPort;
import co.edu.univalle.conductores.application.port.out.ProcessedEventRepositoryPort;
import co.edu.univalle.conductores.domain.Driver;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * Decorador de {@link ProcessedEventRepositoryPort} que avisa al publicador del outbox cuando la
 * transacción aplicó el evento y guardó un evento de salida. Los duplicados no avisan.
 */
public class OutboxWakeUpProcessedEventRepository implements ProcessedEventRepositoryPort {

    private final ProcessedEventRepositoryPort delegate;
    private final OutboxWakeUpPort outboxWakeUp;

    /**
     * Crea el decorador.
     *
     * @param delegate     repositorio real
     * @param outboxWakeUp aviso al publicador del outbox
     */
    public OutboxWakeUpProcessedEventRepository(
            ProcessedEventRepositoryPort delegate, OutboxWakeUpPort outboxWakeUp) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.outboxWakeUp = Objects.requireNonNull(outboxWakeUp, "outboxWakeUp");
    }

    @Override
    public boolean applyOnce(UUID eventId, String eventType, UUID driverId, Instant processedAt,
            Function<Driver, OutboxEvent> change) {
        // The transaction may run the change more than once; the last run is the one committed.
        AtomicReference<OutboxEvent> stored = new AtomicReference<>();
        boolean applied = delegate.applyOnce(eventId, eventType, driverId, processedAt, driver -> {
            OutboxEvent event = change.apply(driver);
            stored.set(event);
            return event;
        });
        if (applied && stored.get() != null) {
            outboxWakeUp.pendingEventsStored();
        }
        return applied;
    }
}
