package co.edu.univalle.conductores.config;

import java.net.URI;
import java.util.List;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Validación del JWT de Cognito en el servicio, enlazada desde {@code app.security.*}.
 *
 * <p>El servicio solo autentica: comprueba que el token sea de nuestro pool y de un app client conocido. Los
 * permisos por grupo, por scope y "el conductor solo ve lo suyo" siguen en el authorizer de API Gateway.
 *
 * @param enabled          activa la validación ({@code SECURITY_ENABLED}); {@code false} solo en desarrollo
 * @param issuerUri        emisor del user pool ({@code SECURITY_ISSUER_URI})
 * @param userClientIds    app clients de personas, aceptados en el {@code aud} de los ID tokens
 *                         ({@code SECURITY_USER_CLIENT_IDS}, separados por comas)
 * @param serviceClientIds app clients de servicios, aceptados en el {@code client_id} de los access tokens
 *                         ({@code SECURITY_SERVICE_CLIENT_IDS}); la misma lista que {@code M2M_CLIENT_IDS}
 *                         del authorizer
 */
@ConfigurationProperties("app.security")
public record ApiSecurityProperties(boolean enabled, String issuerUri, List<String> userClientIds,
        List<String> serviceClientIds) {

    /**
     * Normaliza los valores y valida que la configuración esté completa cuando la validación está activa: sin
     * emisor o sin app client de personas el servicio no arranca, en vez de quedar abierto.
     */
    public ApiSecurityProperties {
        issuerUri = normalizeIssuer(issuerUri);
        userClientIds = clean(userClientIds);
        serviceClientIds = clean(serviceClientIds);
        if (enabled) {
            if (issuerUri == null) {
                throw new IllegalArgumentException(
                        "SECURITY_ISSUER_URI is required when SECURITY_ENABLED is true");
            }
            URI uri = URI.create(issuerUri);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
                throw new IllegalArgumentException("SECURITY_ISSUER_URI must be an https URL, got: " + issuerUri);
            }
            if (userClientIds.isEmpty()) {
                throw new IllegalArgumentException(
                        "SECURITY_USER_CLIENT_IDS is required when SECURITY_ENABLED is true");
            }
        }
    }

    /**
     * Claves públicas del pool, que Cognito publica en {@code <emisor>/.well-known/jwks.json}.
     *
     * @return URL del JWKS
     */
    public String jwkSetUri() {
        return issuerUri + "/.well-known/jwks.json";
    }

    /**
     * App clients de personas como conjunto, para consultas rápidas.
     *
     * @return app clients aceptados en los ID tokens
     */
    public Set<String> userClients() {
        return Set.copyOf(userClientIds);
    }

    /**
     * App clients de servicios como conjunto, para consultas rápidas.
     *
     * @return app clients aceptados en los access tokens
     */
    public Set<String> serviceClients() {
        return Set.copyOf(serviceClientIds);
    }

    private static String normalizeIssuer(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String issuer = value.strip();
        while (issuer.endsWith("/")) {
            issuer = issuer.substring(0, issuer.length() - 1);
        }
        return issuer;
    }

    private static List<String> clean(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream().map(String::strip).filter(id -> !id.isEmpty()).distinct().toList();
    }
}
