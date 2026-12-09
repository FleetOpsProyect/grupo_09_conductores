package co.edu.univalle.conductores.adapter.in.web.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import co.edu.univalle.conductores.adapter.in.web.CorrelationIdFilter;
import co.edu.univalle.conductores.adapter.in.web.DriverController;
import co.edu.univalle.conductores.adapter.in.web.JsonFieldNameResolver;
import co.edu.univalle.conductores.application.port.in.GetDriver;
import co.edu.univalle.conductores.application.port.in.ListDriver;
import co.edu.univalle.conductores.application.port.in.ListValidDrivers;
import co.edu.univalle.conductores.application.port.in.RegisterDriver;
import co.edu.univalle.conductores.application.port.in.ReleaseMedicalBlock;
import co.edu.univalle.conductores.application.port.in.UpdateDriver;
import co.edu.univalle.conductores.config.SecurityConfig;
import co.edu.univalle.conductores.domain.PageResult;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Validación del JWT activa: el servicio rechaza lo que no trae un token aceptado por el decodificador, con el
 * formato de error común. El decodificador es un doble; su configuración real se prueba aparte.
 */
@WebMvcTest(DriverController.class)
@Import({ JsonFieldNameResolver.class, CorrelationIdFilter.class, SecurityConfig.class })
@TestPropertySource(properties = {
    "app.security.enabled=true",
    "app.security.issuer-uri=https://cognito-idp.us-east-1.amazonaws.com/us-east-1_test",
    "app.security.user-client-ids=user-client",
    "app.security.service-client-ids=svc-asignaciones" })
class AuthenticationWebTest {

    private static final String TOKEN = "header.payload.signature";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private RegisterDriver registerDriver;

    @MockitoBean
    private GetDriver getDriver;

    @MockitoBean
    private ListDriver listDriver;

    @MockitoBean
    private ListValidDrivers listValidDrivers;

    @MockitoBean
    private UpdateDriver updateDriver;

    @MockitoBean
    private ReleaseMedicalBlock releaseMedicalBlock;

    @BeforeEach
    void emptyList() {
        when(listDriver.list(any())).thenReturn(new PageResult<>(List.of(), 0, 20, 0));
    }

    @Test
    void requestWithoutTokenReturns401InCommonFormat() throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get("/drivers")).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
        assertThat(response.getHeader("X-Correlation-Id")).isNotBlank();
        assertThat(response.getContentAsString())
                .contains("\"code\":\"UNAUTHORIZED\"")
                .contains("\"path\":\"/drivers\"")
                .doesNotContain(TOKEN);
        verifyNoInteractions(listDriver);
    }

    @Test
    void invalidTokenReturns401AndNeverReachesTheUseCase() throws Exception {
        when(jwtDecoder.decode(TOKEN)).thenThrow(new BadJwtException("signature does not match"));

        MockHttpServletResponse response = mockMvc.perform(get("/drivers")
                .header("Authorization", "Bearer " + TOKEN)).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("\"code\":\"UNAUTHORIZED\"");
        verify(listDriver, never()).list(any());
    }

    @Test
    void unreachableJwksReturns503() throws Exception {
        when(jwtDecoder.decode(TOKEN)).thenThrow(new JwtException("Couldn't retrieve remote JWK set"));

        MockHttpServletResponse response = mockMvc.perform(get("/drivers")
                .header("Authorization", "Bearer " + TOKEN)).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getContentAsString()).contains("\"code\":\"AUTH_UNAVAILABLE\"");
        verifyNoInteractions(listDriver);
    }

    @Test
    void validBearerTokenReachesTheController() throws Exception {
        when(jwtDecoder.decode(TOKEN)).thenReturn(jwt());

        MockHttpServletResponse response = mockMvc.perform(get("/drivers")
                .header("Authorization", "Bearer " + TOKEN)).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void validRawTokenReachesTheControllerLikeThroughTheGateway() throws Exception {
        when(jwtDecoder.decode(TOKEN)).thenReturn(jwt());

        MockHttpServletResponse response = mockMvc.perform(get("/drivers")
                .header("Authorization", TOKEN)).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(200);
        verify(jwtDecoder).decode(TOKEN);
    }

    @Test
    void openApiDocsDoNotRequireToken() throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get("/v3/api-docs")).andReturn().getResponse();

        // springdoc is not loaded in this slice: the request passes security and the route does not exist.
        assertThat(response.getStatus()).isEqualTo(404);
    }

    private static Jwt jwt() {
        Instant now = Instant.now();
        return Jwt.withTokenValue(TOKEN).header("alg", "RS256").subject("user")
                .claim("token_use", "id").audience(List.of("user-client"))
                .issuedAt(now).expiresAt(now.plusSeconds(3600)).build();
    }
}
