package co.edu.univalle.conductores.application.service;

import co.edu.univalle.conductores.application.event.OutboxEvent;
import co.edu.univalle.conductores.application.port.out.DriverRepository;
import co.edu.univalle.conductores.application.port.out.OutboxWakeUpPort;
import co.edu.univalle.conductores.domain.Driver;
import co.edu.univalle.conductores.domain.DriverStatus;
import co.edu.univalle.conductores.domain.PageResult;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * Decorador de {@link DriverRepository} que avisa al publicador del outbox después de cada
 * transacción que guardó un evento. Si la transacción falla, no avisa.
 */
public class OutboxWakeUpDriverRepository implements DriverRepository {

    private final DriverRepository delegate;
    private final OutboxWakeUpPort outboxWakeUp;

    /**
     * Crea el decorador.
     *
     * @param delegate     repositorio real
     * @param outboxWakeUp aviso al publicador del outbox
     */
    public OutboxWakeUpDriverRepository(DriverRepository delegate, OutboxWakeUpPort outboxWakeUp) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.outboxWakeUp = Objects.requireNonNull(outboxWakeUp, "outboxWakeUp");
    }

    @Override
    public void createWithUniquenessAndOutbox(Driver driver, OutboxEvent outboxEvent) {
        delegate.createWithUniquenessAndOutbox(driver, outboxEvent);
        outboxWakeUp.pendingEventsStored();
    }

    @Override
    public void save(Driver driver) {
        delegate.save(driver);
    }

    @Override
    public void updateWithOutbox(Driver driver, OutboxEvent outboxEvent) {
        delegate.updateWithOutbox(driver, outboxEvent);
        outboxWakeUp.pendingEventsStored();
    }

    @Override
    public Optional<Driver> findById(UUID id) {
        return delegate.findById(id);
    }

    @Override
    public PageResult<Driver> findAll(DriverStatus status, int page, int size) {
        return delegate.findAll(status, page, size);
    }

    @Override
    public List<Driver> findCandidates(DriverStatus status) {
        return delegate.findCandidates(status);
    }

    @Override
    public Driver releaseMedical(UUID id, String notes, OffsetDateTime releasedAt,
            Function<Driver, OutboxEvent> release) {
        // The transaction may run the change more than once; the last run is the one committed.
        AtomicReference<OutboxEvent> stored = new AtomicReference<>();
        Driver driver = delegate.releaseMedical(id, notes, releasedAt, current -> {
            OutboxEvent event = release.apply(current);
            stored.set(event);
            return event;
        });
        if (stored.get() != null) {
            outboxWakeUp.pendingEventsStored();
        }
        return driver;
    }
}
