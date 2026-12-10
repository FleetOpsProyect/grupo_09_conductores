package co.edu.univalle.conductores.adapter.in.web.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;

/**
 * Lee el token del encabezado {@code Authorization} igual que el authorizer de API Gateway: con el prefijo
 * {@code Bearer } o el token solo. Así, todo cliente que hoy pasa el authorizer también llega al servicio.
 */
public final class GatewayBearerTokenResolver implements BearerTokenResolver {

    private static final String BEARER_PREFIX = "Bearer ";

    @Override
    public String resolve(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null) {
            return null;
        }
        String token = header.startsWith(BEARER_PREFIX) ? header.substring(BEARER_PREFIX.length()) : header;
        token = token.strip();
        return token.isEmpty() ? null : token;
    }
}
