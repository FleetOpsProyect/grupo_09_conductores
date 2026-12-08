package co.edu.univalle.conductores.application.port.out;

/**
 * Avisa al publicador del outbox que hay eventos nuevos guardados, para que los publique sin esperar
 * a la siguiente consulta periódica a Firestore.
 */
@FunctionalInterface
public interface OutboxWakeUpPort {

    /**
     * Indica que se confirmó una transacción que guardó al menos un evento en el outbox.
     */
    void pendingEventsStored();
}
