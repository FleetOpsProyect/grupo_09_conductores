package co.edu.univalle.conductores.adapter.in.web.security;

import co.edu.univalle.conductores.adapter.in.web.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import tools.jackson.databind.json.JsonMapper;

/**
 * Responde los rechazos de autenticación en el formato de error común.
 *
 * <ul>
 *   <li>{@code 401 UNAUTHORIZED}: falta el token, o es inválido, está vencido o es de otro pool o app client.</li>
 *   <li>{@code 503 AUTH_UNAVAILABLE}: no se pudo descargar el JWKS de Cognito para verificar la firma.</li>
 * </ul>
 *
 * <p>El log dice el motivo, nunca el token.
 */
public final class AuthenticationErrorHandler implements AuthenticationEntryPoint, AuthenticationFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationErrorHandler.class);

    private static final ZoneId BOGOTA_ZONE = ZoneId.of("America/Bogota");

    private final JsonMapper jsonMapper;

    /**
     * Crea el manejador.
     *
     * @param jsonMapper serializador JSON de la aplicación (snake_case)
     */
    public AuthenticationErrorHandler(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException exception) throws IOException {
        handle(request, response, exception);
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException exception) throws IOException {
        handle(request, response, exception);
    }

    private void handle(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
            throws IOException {
        if (exception instanceof AuthenticationServiceException) {
            log.error("Could not verify the token: Cognito JWKS unavailable ({})", exception.getMessage());
            write(request, response, HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE",
                    "No se pudo verificar el token en este momento");
            return;
        }
        log.warn("Request rejected: {}", exception.getMessage());
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        write(request, response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Falta el token o no es válido");
    }

    private void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String code,
            String message) throws IOException {
        ErrorResponse body = new ErrorResponse(code, message, OffsetDateTime.now(BOGOTA_ZONE),
                request.getRequestURI(), List.of());
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        jsonMapper.writeValue(response.getOutputStream(), body);
    }
}
