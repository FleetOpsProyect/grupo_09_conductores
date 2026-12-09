package co.edu.univalle.conductores.adapter.out.auth;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Obtiene el token de servicio de Cognito con el flujo OAuth2 {@code client_credentials} y lo reutiliza
 * mientras es válido.
 *
 * <p>Cognito cobra cada token emitido, por eso el token se guarda en memoria y solo se pide otro cuando
 * faltan menos de 5 minutos para que venza (o la mitad de su vigencia, si es más corta), o cuando
 * {@link #invalidate()} lo descarta. Nunca se registra el token ni el secreto.
 */
public class ClientCredentialsTokenProvider {

    private static final Logger LOGGER = LoggerFactory.getLogger(ClientCredentialsTokenProvider.class);
    private static final Duration REFRESH_MARGIN = Duration.ofMinutes(5);

    private final RestClient restClient;
    private final String tokenUrl;
    private final String clientId;
    private final String clientSecret;
    private final Clock clock;

    private String token;
    private Instant refreshAt = Instant.MIN;

    /**
     * Crea el proveedor de tokens.
     *
     * @param restClient   cliente HTTP con los timeouts hacia Cognito
     * @param tokenUrl     endpoint {@code /oauth2/token} del dominio de Cognito
     * @param clientId     app client de este servicio
     * @param clientSecret secreto del app client
     * @param clock        reloj para calcular el vencimiento
     */
    public ClientCredentialsTokenProvider(
            RestClient restClient, String tokenUrl, String clientId, String clientSecret, Clock clock) {
        this.restClient = Objects.requireNonNull(restClient, "restClient");
        this.tokenUrl = Objects.requireNonNull(tokenUrl, "tokenUrl");
        this.clientId = Objects.requireNonNull(clientId, "clientId");
        this.clientSecret = Objects.requireNonNull(clientSecret, "clientSecret");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Devuelve un token vigente: el guardado o uno nuevo si está por vencer.
     *
     * @return access token para el encabezado {@code Authorization: Bearer}
     * @throws ServiceTokenException si Cognito no responde o no entrega un token
     */
    public synchronized String token() {
        if (token == null || !clock.instant().isBefore(refreshAt)) {
            requestToken();
        }
        return token;
    }

    /**
     * Descarta el token guardado para que la siguiente llamada pida uno nuevo.
     */
    public synchronized void invalidate() {
        token = null;
    }

    private void requestToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        TokenResponse response;
        try {
            response = restClient.post()
                    .uri(tokenUrl)
                    .headers(headers -> headers.setBasicAuth(clientId, clientSecret))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(TokenResponse.class);
        } catch (RestClientException ex) {
            throw new ServiceTokenException("No se pudo obtener el token de servicio de Cognito", ex);
        }
        if (response == null || response.accessToken() == null || response.accessToken().isBlank()
                || response.expiresIn() <= 0) {
            throw new ServiceTokenException("Cognito respondió sin access_token o sin expires_in válido");
        }
        Duration validity = Duration.ofSeconds(response.expiresIn());
        Duration half = validity.dividedBy(2);
        Duration margin = half.compareTo(REFRESH_MARGIN) < 0 ? half : REFRESH_MARGIN;
        token = response.accessToken();
        refreshAt = clock.instant().plus(validity).minus(margin);
        LOGGER.info("Service token obtained from Cognito, valid for {} s", response.expiresIn());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("expires_in") long expiresIn) {
    }
}
