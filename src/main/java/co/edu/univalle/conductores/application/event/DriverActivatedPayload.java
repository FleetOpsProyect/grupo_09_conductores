package co.edu.univalle.conductores.application.event;

import java.util.UUID;

/**
 * Datos publicados cuando un conductor queda activo.
 *
 * @param driverId identificador del conductor
 * @param fullName nombre completo del conductor
 * @param email    correo del conductor, para la réplica de destinatarios de Notificaciones (G4)
 */
public record DriverActivatedPayload(UUID driverId, String fullName, String email) {
}