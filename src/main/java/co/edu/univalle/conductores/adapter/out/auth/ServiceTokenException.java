package co.edu.univalle.conductores.adapter.out.auth;

/**
 * No se pudo obtener el token de servicio de Cognito.
 */
public class ServiceTokenException extends RuntimeException {

    /**
     * Crea la excepción con su mensaje.
     *
     * @param message descripción del fallo, sin secretos ni tokens
     */
    public ServiceTokenException(String message) {
        super(message);
    }

    /**
     * Crea la excepción con su mensaje y la causa.
     *
     * @param message descripción del fallo, sin secretos ni tokens
     * @param cause   error original
     */
    public ServiceTokenException(String message, Throwable cause) {
        super(message, cause);
    }
}
