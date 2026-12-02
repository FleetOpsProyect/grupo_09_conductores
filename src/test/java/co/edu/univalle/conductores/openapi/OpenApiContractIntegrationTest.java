package co.edu.univalle.conductores.openapi;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.conductores.BaseIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

/**
 * Verifica que la especificación OpenAPI publique el contrato de las historias de usuario (TEC-02).
 */
class OpenApiContractIntegrationTest extends BaseIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @LocalServerPort
    private int port;

    private JsonNode spec;
    private ResponseEntity<String> specResponse;

    @BeforeEach
    void loadSpec() throws Exception {
        specResponse = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .build()
                .get()
                .uri("/v3/api-docs")
                .retrieve()
                .toEntity(String.class);
        spec = MAPPER.readTree(specResponse.getBody());
    }

    @Test
    void apiDocsIncludesSecurityHeaders() {
        assertThat(specResponse.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(specResponse.getHeaders().getFirst("Cross-Origin-Resource-Policy")).isEqualTo("same-origin");
    }

    @Test
    void publishesTitleVersionAndBearerScheme() {
        assertThat(spec.at("/info/title").asText())
                .isEqualTo("FleetOps - Microservicio de Conductores (G09)");
        assertThat(spec.at("/info/version").asText()).isEqualTo("1.0.0");
        JsonNode bearer = spec.at("/components/securitySchemes/bearerAuth");
        assertThat(bearer.path("type").asText()).isEqualTo("http");
        assertThat(bearer.path("scheme").asText()).isEqualTo("bearer");
        assertThat(bearer.path("bearerFormat").asText()).isEqualTo("JWT");
        assertThat(spec.path("security").toString()).contains("bearerAuth");
    }

    @Test
    void responseCodesMatchUserStories() {
        assertThat(codes("/drivers", "post")).containsExactlyInAnyOrder("201", "400", "401", "403", "409", "503");
        assertThat(codes("/drivers", "get")).containsExactlyInAnyOrder("200", "400", "401", "403", "503");
        assertThat(codes("/drivers/{id}", "get")).containsExactlyInAnyOrder("200", "401", "403", "404", "503");
        assertThat(codes("/drivers/{id}", "put")).containsExactlyInAnyOrder("200", "400", "401", "403", "404", "503");
        assertThat(codes("/drivers/{id}/medical-release", "post"))
                .containsExactlyInAnyOrder("200", "400", "401", "403", "404", "409", "503");
    }

    @Test
    void fleetAdminRoutesDocumentGatewayResponsesInsteadOfPhaseTwo() {
        for (String operation : new String[] {
            "~1drivers/post", "~1drivers/get", "~1drivers~1{id}/put",
            "~1drivers~1{id}~1medical-release/post"}) {
            String pointer = "/paths/" + operation;
            assertThat(spec.at(pointer + "/description").asText())
                    .as(operation)
                    .contains("FLEET_ADMIN", "authorizer")
                    .doesNotContain("Fase 2", "ROLE_NOT_AUTHORIZED");
            assertThat(spec.at(pointer + "/responses/401/description").asText()).contains("API Gateway");
            assertThat(spec.at(pointer + "/responses/403/description").asText())
                    .contains("API Gateway", "FLEET_ADMIN");
            assertThat(spec.at(pointer + "/responses/403/content").toString()).contains("GatewayErrorResponse");
        }
        assertThat(properties(spec.at("/components/schemas/GatewayErrorResponse"))).containsExactly("message");
    }

    @Test
    void infoDescribesTheGatewayAuthorizer() {
        assertThat(spec.at("/info/description").asText())
                .contains("fleetops-authorizer", "FLEET_ADMIN", "DRIVER", "custom:driver_id")
                .doesNotContain("Fase 2", "superusuario");
    }

    @Test
    void errorSchemaIncludesFieldErrors() {
        JsonNode schemas = spec.at("/components/schemas");
        assertThat(properties(schemas.path("ErrorResponse")))
                .contains("code", "message", "timestamp", "path", "errors");
        assertThat(spec.at("/paths/~1drivers/post/responses/409/content").toString())
                .contains("ErrorResponse");
    }

    @Test
    void ownRecordRuleIsDocumentedAsAppliedByTheGateway() {
        String pointer = "/paths/~1drivers~1{id}/get";
        assertThat(spec.at(pointer + "/description").asText())
                .contains("solo el propio", "custom:driver_id", "FLEET_ADMIN", "DRIVER", "403", "authorizer")
                .doesNotContain("Fase 2", "ACCESS_DENIED");
        assertThat(spec.at(pointer + "/responses/403/description").asText())
                .contains("API Gateway", "custom:driver_id");
        assertThat(spec.at(pointer + "/responses/403/content").toString()).contains("GatewayErrorResponse");
        assertThat(spec.at(pointer + "/responses/401/content").toString()).contains("GatewayErrorResponse");
    }

    private Set<String> codes(String path, String method) {
        Set<String> codes = new HashSet<>();
        spec.path("paths").path(path).path(method).path("responses").fieldNames().forEachRemaining(codes::add);
        return codes;
    }

    private static Set<String> properties(JsonNode schema) {
        Set<String> names = new HashSet<>();
        schema.path("properties").fieldNames().forEachRemaining(names::add);
        return names;
    }
}
