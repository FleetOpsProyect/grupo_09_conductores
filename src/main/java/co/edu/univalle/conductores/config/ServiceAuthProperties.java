package co.edu.univalle.conductores.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Credencial de servicio de Conductores ante otros microservicios (OAuth2 {@code client_credentials} de
 * Cognito), enlazada desde {@code app.service-auth.*}.
 *
 * <p>Sin {@code M2M_CLIENT_ID} las llamadas salen sin token (desarrollo local y pruebas). Con
 * {@code M2M_CLIENT_ID}, el secreto y la URL del token son obligatorios.
 *
 * @param clientId     app client de este servicio ({@code M2M_CLIENT_ID}); vacío desactiva el token
 * @param clientSecret secreto del app client ({@code M2M_CLIENT_SECRET})
 * @param tokenUrl     endpoint {@code /oauth2/token} del dominio de Cognito ({@code M2M_TOKEN_URL})
 * @param timeoutMs    tiempo máximo de espera hacia Cognito en milisegundos ({@code M2M_TOKEN_TIMEOUT_MS})
 */
@ConfigurationProperties("app.service-auth")
public record ServiceAuthProperties(String clientId, String clientSecret, String tokenUrl, long timeoutMs) {

    /**
     * Normaliza los valores vacíos y valida que la configuración esté completa cuando se activa.
     */
    public ServiceAuthProperties {
        clientId = blankToNull(clientId);
        clientSecret = blankToNull(clientSecret);
        tokenUrl = blankToNull(tokenUrl);
        if (clientId != null && (clientSecret == null || tokenUrl == null)) {
            throw new IllegalArgumentException(
                    "M2M_CLIENT_SECRET and M2M_TOKEN_URL are required when M2M_CLIENT_ID is set");
        }
        if (timeoutMs < 1) {
            throw new IllegalArgumentException(
                    "app.service-auth.timeout-ms (M2M_TOKEN_TIMEOUT_MS) must be at least 1 ms, got: " + timeoutMs);
        }
    }

    /**
     * Indica si hay credencial de servicio configurada.
     *
     * @return {@code true} si las llamadas salientes deben llevar token de servicio
     */
    public boolean enabled() {
        return clientId != null;
    }

    /**
     * No incluye el secreto, para que no aparezca en logs ni en mensajes de error.
     */
    @Override
    public String toString() {
        return "ServiceAuthProperties[clientId=" + clientId + ", tokenUrl=" + tokenUrl
                + ", timeoutMs=" + timeoutMs + "]";
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
