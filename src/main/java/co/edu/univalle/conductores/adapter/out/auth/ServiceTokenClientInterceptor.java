package co.edu.univalle.conductores.adapter.out.auth;

import java.io.IOException;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Agrega el token de servicio ({@code Authorization: Bearer}) a las llamadas que pasan por API Gateway.
 *
 * <p>El authorizer responde 403 tanto si el token venció como si le falta el scope. Por eso, ante un 403
 * descarta el token, pide uno nuevo y reintenta una sola vez; si vuelve a dar 403, devuelve esa respuesta.
 *
 * <p>Sin proveedor ({@link #disabled()}) deja pasar la petición sin token: es el modo de desarrollo local
 * y de pruebas, cuando no hay credenciales de servicio configuradas.
 */
public class ServiceTokenClientInterceptor implements ClientHttpRequestInterceptor {

    private final ClientCredentialsTokenProvider tokenProvider;

    /**
     * Crea el interceptor con el proveedor de tokens.
     *
     * @param tokenProvider proveedor del token de servicio; {@code null} desactiva el interceptor
     */
    public ServiceTokenClientInterceptor(ClientCredentialsTokenProvider tokenProvider) {
        this.tokenProvider = tokenProvider;
    }

    /**
     * Crea un interceptor que no agrega token.
     *
     * @return interceptor desactivado
     */
    public static ServiceTokenClientInterceptor disabled() {
        return new ServiceTokenClientInterceptor(null);
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        if (tokenProvider == null) {
            return execution.execute(request, body);
        }
        request.getHeaders().setBearerAuth(currentToken());
        ClientHttpResponse response = execution.execute(request, body);
        if (response.getStatusCode().value() != HttpStatus.FORBIDDEN.value()) {
            return response;
        }
        response.close();
        tokenProvider.invalidate();
        request.getHeaders().setBearerAuth(currentToken());
        return execution.execute(request, body);
    }

    /**
     * Un fallo al pedir el token se convierte en {@link IOException} para que {@code RestClient} lo trate
     * como error de E/S y el llamador lo maneje igual que una dependencia caída.
     */
    private String currentToken() throws IOException {
        try {
            return tokenProvider.token();
        } catch (ServiceTokenException ex) {
            throw new IOException(ex.getMessage(), ex);
        }
    }
}
