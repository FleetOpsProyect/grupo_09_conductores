package co.edu.univalle.conductores.application.service;

import co.edu.univalle.conductores.application.event.EventEnvelope;
import co.edu.univalle.conductores.application.event.OutboxEvent;
import co.edu.univalle.conductores.application.logging.LogContext;
import co.edu.univalle.conductores.application.port.out.EventMetricsPort;
import co.edu.univalle.conductores.application.port.out.EventPublisherPort;
import co.edu.univalle.conductores.application.port.out.OutboxRepositoryPort;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

/**
 * Publica los eventos pendientes del outbox y actualiza su estado de entrega.
 */
public class OutboxPublisher {

    private static final Logger LOGGER = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxRepositoryPort outboxRepository;
    private final EventPublisherPort eventPublisher;
    private final EventMetricsPort eventMetrics;

    /**
     * Crea el publicador del outbox.
     *
     * @param outboxRepository puerto para consultar y actualizar eventos pendientes
     * @param eventPublisher puerto para enviar eventos al broker
     * @param eventMetrics métricas de publicación del outbox
     */
    public OutboxPublisher(
            OutboxRepositoryPort outboxRepository,
            EventPublisherPort eventPublisher,
            EventMetricsPort eventMetrics) {
        this.outboxRepository = outboxRepository;
        this.eventPublisher = eventPublisher;
        this.eventMetrics = eventMetrics;
    }

    /**
     * Publica un lote de eventos pendientes.
     *
     * <p>Si no hay pendientes, solo hace una consulta a Firestore: el conteo para la métrica se omite
     * porque una consulta vacía ya indica que hay cero.
     *
     * @param limit máximo de eventos a procesar en este lote
     * @return {@code true} si el lote salió lleno y se publicó al menos un evento: puede quedar más
     *         pendiente y conviene consultar de nuevo enseguida. Si ninguno se publicó (SNS caído), es
     *         {@code false} para no repetir la consulta en bucle.
     */
    public boolean publishPending(int limit) {
        List<OutboxEvent> events = outboxRepository.findPending(limit);
        if (events.isEmpty()) {
            eventMetrics.setPendingEvents(0);
            return false;
        }
        int sent = 0;
        for (OutboxEvent event : events) {
            EventEnvelope envelope = event.envelope();
            MDC.put(LogContext.EVENT_ID, String.valueOf(envelope.eventId()));
            MDC.put(LogContext.EVENT_TYPE, envelope.eventType());
            MDC.put(LogContext.CORRELATION_ID, String.valueOf(envelope.correlationId()));
            try {
                if (publish(envelope)) {
                    sent++;
                }
            } finally {
                MDC.remove(LogContext.EVENT_ID);
                MDC.remove(LogContext.EVENT_TYPE);
                MDC.remove(LogContext.CORRELATION_ID);
            }
        }
        eventMetrics.setPendingEvents(outboxRepository.countPending());
        return events.size() >= limit && sent > 0;
    }

    private boolean publish(EventEnvelope envelope) {
        try {
            eventPublisher.publish(envelope);
        } catch (RuntimeException ex) {
            eventMetrics.recordPublicationFailure(envelope.eventType());
            outboxRepository.recordPublishFailure(envelope.eventId());
            LOGGER.warn("SNS publication failed for event {} ({})", envelope.eventId(), envelope.eventType(), ex);
            return false;
        }
        outboxRepository.markAsSent(envelope.eventId());
        eventMetrics.recordPublished(envelope.eventType());
        return true;
    }
}
