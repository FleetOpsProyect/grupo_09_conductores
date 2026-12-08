package co.edu.univalle.conductores.adapter.in.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Agrega encabezados HTTP de seguridad a todas las respuestas del servicio.
 *
 * <p>Resuelve los hallazgos reportados por OWASP ZAP:
 * <ul>
 *   <li>{@code X-Content-Type-Options: nosniff} para evitar MIME-sniffing.</li>
 *   <li>{@code Cross-Origin-Resource-Policy: same-origin} para proteger los recursos de la API frente
 *       a cargas desde otros orígenes.</li>
 * </ul>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class SecurityHeadersFilter extends OncePerRequestFilter {

    static final String X_CONTENT_TYPE_OPTIONS = "X-Content-Type-Options";
    static final String X_CONTENT_TYPE_OPTIONS_VALUE = "nosniff";
    static final String CORP_HEADER = "Cross-Origin-Resource-Policy";
    static final String CORP_VALUE = "same-origin";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader(X_CONTENT_TYPE_OPTIONS, X_CONTENT_TYPE_OPTIONS_VALUE);
        response.setHeader(CORP_HEADER, CORP_VALUE);
        chain.doFilter(request, response);
    }
}
