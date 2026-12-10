package co.edu.univalle.conductores.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import co.edu.univalle.conductores.application.port.in.GetDriver;
import co.edu.univalle.conductores.application.port.in.ListDriver;
import co.edu.univalle.conductores.application.port.in.ListValidDrivers;
import co.edu.univalle.conductores.application.port.in.RegisterDriver;
import co.edu.univalle.conductores.application.port.in.ReleaseMedicalBlock;
import co.edu.univalle.conductores.application.port.in.UpdateDriver;
import co.edu.univalle.conductores.domain.PageResult;
import java.util.List;
import co.edu.univalle.conductores.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifica que los encabezados de seguridad HTTP estén presentes en respuestas exitosas y de error.
 */
@WebMvcTest(DriverController.class)
@Import({ JsonFieldNameResolver.class, CorrelationIdFilter.class, SecurityHeadersFilter.class, SecurityConfig.class })
class SecurityHeadersWebTest {

    @Autowired
    private MockMvc mockMvc;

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

    @Test
    void listDriversIncludesSecurityHeaders() throws Exception {
        when(listDriver.list(any())).thenReturn(new PageResult<>(List.of(), 0, 20, 0));

        MockHttpServletResponse response = mockMvc.perform(get("/drivers")).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(200);
        assertSecurityHeaders(response);
    }

    @Test
    void errorResponsesIncludeSecurityHeaders() throws Exception {
        MockHttpServletResponse badRequest = mockMvc.perform(get("/drivers").param("size", "999"))
                .andReturn().getResponse();
        MockHttpServletResponse notFound = mockMvc.perform(get("/drivers/not-a-uuid"))
                .andReturn().getResponse();

        assertThat(badRequest.getStatus()).isEqualTo(400);
        assertSecurityHeaders(badRequest);
        assertThat(notFound.getStatus()).isEqualTo(404);
        assertSecurityHeaders(notFound);
    }

    private static void assertSecurityHeaders(MockHttpServletResponse response) {
        assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getHeader("Cross-Origin-Resource-Policy")).isEqualTo("same-origin");
    }
}
