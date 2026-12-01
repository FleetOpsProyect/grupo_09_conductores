package co.edu.univalle.conductores.actuator;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.conductores.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.web.client.RestClient;

/**
 * With Firestore DOWN, liveness stays UP (it does not depend on Firestore, so the Docker healthcheck
 * does not spend Firestore reads), while /health and /health/readiness report 503.
 */
class HealthGroupsFirestoreDownIntegrationTest extends BaseIntegrationTest {

    @TestBean(name = "firestoreHealthIndicator", methodName = "firestoreDown")
    private HealthIndicator firestoreHealthIndicator;

    @LocalManagementPort
    private int managementPort;

    static HealthIndicator firestoreDown() {
        return () -> Health.down().build();
    }

    @Test
    void livenessIsUpWhenFirestoreIsDown() {
        assertThat(status("/health/liveness")).isEqualTo(HttpStatus.OK);
    }

    @Test
    void readinessIsUnavailableWhenFirestoreIsDown() {
        assertThat(status("/health/readiness")).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void healthIsUnavailableWhenFirestoreIsDown() {
        assertThat(status("/health")).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    private HttpStatus status(String path) {
        return HttpStatus.valueOf(RestClient.builder()
                .baseUrl("http://localhost:" + managementPort)
                .defaultStatusHandler(status -> true, (request, response) -> { })
                .build()
                .get().uri(path).retrieve().toBodilessEntity().getStatusCode().value());
    }
}
