package co.edu.univalle.conductores.security;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.conductores.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.RestClient;

/**
 * Contexto completo con la validación del JWT activa y el decodificador real: la API exige token, y Actuator, en
 * el puerto de gestión, sigue abierto para el healthcheck de Docker y Prometheus. Ninguna prueba necesita llegar
 * a Cognito: un token mal formado se rechaza antes de descargar el JWKS.
 */
@TestPropertySource(properties = {
    "app.security.enabled=true",
    "app.security.issuer-uri=https://cognito-idp.us-east-1.amazonaws.com/us-east-1_test",
    "app.security.user-client-ids=user-client" })
class SecurityEnabledIntegrationTest extends BaseIntegrationTest {

    @LocalServerPort
    private int apiPort;

    @LocalManagementPort
    private int managementPort;

    @Test
    void apiWithoutTokenReturns401() {
        ResponseEntity<String> response = client(apiPort).get().uri("/drivers").retrieve().toEntity(String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).contains("\"code\":\"UNAUTHORIZED\"");
    }

    @Test
    void apiWithMalformedTokenReturns401() {
        ResponseEntity<String> response = client(apiPort).get().uri("/drivers")
                .header("Authorization", "Bearer not-a-jwt").retrieve().toEntity(String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void actuatorStaysOpenOnTheManagementPort() {
        assertThat(client(managementPort).get().uri("/health/liveness").retrieve().toEntity(String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(client(managementPort).get().uri("/metrics").retrieve().toEntity(String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private static RestClient client(int port) {
        return RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(status -> true, (request, response) -> { })
                .build();
    }
}
