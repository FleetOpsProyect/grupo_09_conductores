package co.edu.univalle.conductores.adapter.out.auth;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.edu.univalle.conductores.adapter.out.documentacion.CorrelationIdClientInterceptor;
import co.edu.univalle.conductores.application.port.out.DocumentValidityPort;
import co.edu.univalle.conductores.config.DocumentacionClientConfig;
import co.edu.univalle.conductores.config.DocumentacionProperties;
import co.edu.univalle.conductores.domain.DocumentationUnavailableException;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.RestClient;

/**
 * Token de servicio (client_credentials) en las llamadas a Documentación: WireMock hace de Cognito
 * ({@code /oauth2/token}) y de Documentación, y la petición pasa por la cadena real de interceptores.
 */
class ServiceTokenWireMockTest {

    private static final String TOKEN_PATH = "/oauth2/token";
    private static final String VALIDITY_PATH = "/documents/validity-check";
    private static final String CLIENT_ID = "svc-conductores-id";
    private static final String CLIENT_SECRET = "svc-conductores-secret";
    private static final LocalDate VALID_UNTIL = LocalDate.of(2026, 12, 31);

    @RegisterExtension
    static WireMockExtension wireMock = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-09T12:00:00Z"));
    private final List<UUID> ids = List.of(UUID.randomUUID());

    @BeforeEach
    void stubDocumentacion() {
        wireMock.stubFor(get(urlPathEqualTo(VALIDITY_PATH))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"data\": []}")));
    }

    @Test
    void sendsBearerTokenObtainedWithClientCredentialsAndReusesIt() {
        stubToken("token-1", 43200);
        DocumentValidityPort port = portWith(enabledInterceptor());

        port.findDriversWithValidLicense(ids, VALID_UNTIL);
        port.findDriversWithValidLicense(ids, VALID_UNTIL);

        String basic = Base64.getEncoder().encodeToString((CLIENT_ID + ":" + CLIENT_SECRET).getBytes());
        wireMock.verify(1, postRequestedFor(urlPathEqualTo(TOKEN_PATH))
                .withHeader("Authorization", equalTo("Basic " + basic))
                .withHeader("Content-Type", containing("application/x-www-form-urlencoded"))
                .withRequestBody(equalTo("grant_type=client_credentials")));
        wireMock.verify(2, getRequestedFor(urlPathEqualTo(VALIDITY_PATH))
                .withHeader("Authorization", equalTo("Bearer token-1")));
    }

    @Test
    void requestsNewTokenFiveMinutesBeforeItExpires() {
        stubToken("token-1", 43200);
        DocumentValidityPort port = portWith(enabledInterceptor());

        port.findDriversWithValidLicense(ids, VALID_UNTIL);
        clock.advance(Duration.ofHours(12).minusMinutes(5).minusSeconds(1));
        port.findDriversWithValidLicense(ids, VALID_UNTIL);
        wireMock.verify(1, postRequestedFor(urlPathEqualTo(TOKEN_PATH)));

        clock.advance(Duration.ofSeconds(1));
        port.findDriversWithValidLicense(ids, VALID_UNTIL);
        wireMock.verify(2, postRequestedFor(urlPathEqualTo(TOKEN_PATH)));
    }

    @Test
    void shortLivedTokenIsRenewedAtHalfItsValidity() {
        stubToken("token-1", 60);
        DocumentValidityPort port = portWith(enabledInterceptor());

        port.findDriversWithValidLicense(ids, VALID_UNTIL);
        clock.advance(Duration.ofSeconds(29));
        port.findDriversWithValidLicense(ids, VALID_UNTIL);
        wireMock.verify(1, postRequestedFor(urlPathEqualTo(TOKEN_PATH)));

        clock.advance(Duration.ofSeconds(1));
        port.findDriversWithValidLicense(ids, VALID_UNTIL);
        wireMock.verify(2, postRequestedFor(urlPathEqualTo(TOKEN_PATH)));
    }

    @Test
    void forbiddenResponseRenewsTheTokenAndRetriesOnce() {
        wireMock.stubFor(post(urlPathEqualTo(TOKEN_PATH)).inScenario("token")
                .whenScenarioStateIs(Scenario.STARTED).willSetStateTo("renewed")
                .willReturn(tokenResponse("old-token", 43200)));
        wireMock.stubFor(post(urlPathEqualTo(TOKEN_PATH)).inScenario("token")
                .whenScenarioStateIs("renewed")
                .willReturn(tokenResponse("new-token", 43200)));
        wireMock.stubFor(get(urlPathEqualTo(VALIDITY_PATH))
                .withHeader("Authorization", equalTo("Bearer old-token"))
                .willReturn(aResponse().withStatus(403).withBody("{\"message\":\"Forbidden\"}")));
        UUID valid = ids.get(0);
        wireMock.stubFor(get(urlPathEqualTo(VALIDITY_PATH))
                .withHeader("Authorization", equalTo("Bearer new-token"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"data\": [{\"owner_id\": \"" + valid + "\"}]}")));

        assertThat(portWith(enabledInterceptor()).findDriversWithValidLicense(ids, VALID_UNTIL))
                .containsExactly(valid);
        wireMock.verify(2, postRequestedFor(urlPathEqualTo(TOKEN_PATH)));
        wireMock.verify(2, getRequestedFor(urlPathEqualTo(VALIDITY_PATH)));
    }

    @Test
    void forbiddenAgainAfterRenewingIsNotRetriedInALoop() {
        stubToken("token-1", 43200);
        wireMock.stubFor(get(urlPathEqualTo(VALIDITY_PATH))
                .willReturn(aResponse().withStatus(403).withBody("{\"message\":\"Forbidden\"}")));

        assertThatThrownBy(() -> portWith(enabledInterceptor()).findDriversWithValidLicense(ids, VALID_UNTIL))
                .isInstanceOf(DocumentationUnavailableException.class);
        wireMock.verify(2, postRequestedFor(urlPathEqualTo(TOKEN_PATH)));
        wireMock.verify(2, getRequestedFor(urlPathEqualTo(VALIDITY_PATH)));
    }

    @Test
    void cognitoErrorIsReportedAsDocumentacionUnavailableWithoutCallingIt() {
        wireMock.stubFor(post(urlPathEqualTo(TOKEN_PATH)).willReturn(aResponse().withStatus(500)));

        assertThatThrownBy(() -> portWith(enabledInterceptor()).findDriversWithValidLicense(ids, VALID_UNTIL))
                .isInstanceOf(DocumentationUnavailableException.class);
        wireMock.verify(0, getRequestedFor(urlPathEqualTo(VALIDITY_PATH)));
    }

    @Test
    void tokenResponseWithoutAccessTokenIsRejected() {
        wireMock.stubFor(post(urlPathEqualTo(TOKEN_PATH)).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json").withBody("{\"expires_in\": 43200}")));
        ClientCredentialsTokenProvider provider = provider();

        assertThatThrownBy(provider::token)
                .isInstanceOf(ServiceTokenException.class)
                .hasMessageNotContaining(CLIENT_SECRET);
    }

    @Test
    void tokenResponseWithoutExpiresInIsRejected() {
        wireMock.stubFor(post(urlPathEqualTo(TOKEN_PATH)).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json").withBody("{\"access_token\": \"token-1\"}")));

        assertThatThrownBy(provider()::token).isInstanceOf(ServiceTokenException.class);
    }

    @Test
    void emptyTokenResponseIsRejected() {
        wireMock.stubFor(post(urlPathEqualTo(TOKEN_PATH)).willReturn(aResponse().withStatus(200)));

        assertThatThrownBy(provider()::token).isInstanceOf(ServiceTokenException.class);
    }

    @Test
    void disabledInterceptorSendsNoAuthorizationHeader() {
        portWith(ServiceTokenClientInterceptor.disabled()).findDriversWithValidLicense(ids, VALID_UNTIL);

        wireMock.verify(0, postRequestedFor(urlPathEqualTo(TOKEN_PATH)));
        wireMock.verify(getRequestedFor(urlPathEqualTo(VALIDITY_PATH)).withHeader("Authorization", absent()));
    }

    private void stubToken(String token, long expiresIn) {
        wireMock.stubFor(post(urlPathEqualTo(TOKEN_PATH)).willReturn(tokenResponse(token, expiresIn)));
    }

    private static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder tokenResponse(
            String token, long expiresIn) {
        return aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                .withBody("{\"access_token\":\"%s\",\"expires_in\":%d,\"token_type\":\"Bearer\"}"
                        .formatted(token, expiresIn));
    }

    private ClientCredentialsTokenProvider provider() {
        return new ClientCredentialsTokenProvider(
                RestClient.create(), wireMock.baseUrl() + TOKEN_PATH, CLIENT_ID, CLIENT_SECRET, clock);
    }

    private ServiceTokenClientInterceptor enabledInterceptor() {
        return new ServiceTokenClientInterceptor(provider());
    }

    private DocumentValidityPort portWith(ServiceTokenClientInterceptor interceptor) {
        DocumentacionClientConfig config = new DocumentacionClientConfig();
        DocumentacionProperties props = new DocumentacionProperties(wireMock.baseUrl(), 2000, null);
        return config.documentValidityPort(
                props, new CorrelationIdClientInterceptor(), interceptor, config.documentacionCircuitBreaker(props));
    }

    /** Reloj que avanza solo cuando el test lo pide. */
    private static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
