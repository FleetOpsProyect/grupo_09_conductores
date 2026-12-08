package co.edu.univalle.conductores.adapter.in.scheduling;

import co.edu.univalle.conductores.application.port.out.OutboxWakeUpPort;
import co.edu.univalle.conductores.application.service.OutboxPublisher;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Disparador del publicador del outbox.
 *
 * <p>Cada consulta a Firestore gasta al menos una lectura de la cuota diaria aunque no devuelva nada,
 * por eso no consulta a ciegas en cada ciclo. Cada {@code wake-up-check-ms} revisa en memoria si debe
 * publicar, y solo consulta Firestore cuando:
 * <ul>
 *   <li>un caso de uso avisó que guardó eventos ({@link #pendingEventsStored()}),</li>
 *   <li>el lote anterior salió lleno y se publicó al menos un evento: puede quedar más pendiente, o</li>
 *   <li>pasó {@code publish-interval-ms} desde la última consulta: es el respaldo para los eventos
 *       que fallaron al publicarse o que quedaron pendientes de antes de un reinicio.</li>
 * </ul>
 */
@Component
@EnableScheduling
@ConditionalOnProperty(prefix = "app.outbox", name = "publisher-enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPublisherScheduler implements OutboxWakeUpPort {

    private final OutboxPublisher outboxPublisher;
    private final int batchSize;
    private final long fallbackIntervalMs;
    private final Clock clock;

    /** Starts true so the first cycle publishes what was left pending before startup. */
    private final AtomicBoolean wakeUpRequested = new AtomicBoolean(true);

    private long lastPollMillis;

    /**
     * Crea el disparador del outbox.
     *
     * @param outboxPublisher    servicio que publica los eventos pendientes
     * @param batchSize          tamaño máximo de cada lote
     * @param fallbackIntervalMs tiempo máximo entre consultas a Firestore sin avisos
     * @param clock              reloj de la aplicación
     */
    public OutboxPublisherScheduler(
            OutboxPublisher outboxPublisher,
            @Value("${app.outbox.batch-size:50}") int batchSize,
            @Value("${app.outbox.publish-interval-ms:60000}") long fallbackIntervalMs,
            Clock clock) {
        this.outboxPublisher = outboxPublisher;
        this.batchSize = batchSize;
        this.fallbackIntervalMs = fallbackIntervalMs;
        this.clock = clock;
    }

    /**
     * Pide publicar en el siguiente ciclo. No consulta Firestore: solo marca el aviso en memoria.
     */
    @Override
    public void pendingEventsStored() {
        wakeUpRequested.set(true);
    }

    /**
     * Publica los eventos pendientes si hubo un aviso o venció el intervalo de respaldo.
     */
    @Scheduled(fixedDelayString = "${app.outbox.wake-up-check-ms:500}")
    public void publishPendingEvents() {
        long now = clock.millis();
        boolean fallbackDue = now - lastPollMillis >= fallbackIntervalMs;
        if (!wakeUpRequested.getAndSet(false) && !fallbackDue) {
            return;
        }
        lastPollMillis = now;
        if (outboxPublisher.publishPending(batchSize)) {
            wakeUpRequested.set(true);
        }
    }
}
