package co.edu.univalle.conductores.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SecurityHeadersFilterTest {

    private final SecurityHeadersFilter filter = new SecurityHeadersFilter();

    @Test
    void setsSecurityHeadersOnSuccessfulRequests() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/drivers");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> { });

        assertThat(response.getHeader(SecurityHeadersFilter.X_CONTENT_TYPE_OPTIONS))
                .isEqualTo(SecurityHeadersFilter.X_CONTENT_TYPE_OPTIONS_VALUE);
        assertThat(response.getHeader(SecurityHeadersFilter.CORP_HEADER))
                .isEqualTo(SecurityHeadersFilter.CORP_VALUE);
    }

    @Test
    void setsSecurityHeadersOnOpenApiDocsAndPreservesHeadersWhenChainThrows() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v3/api-docs");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> filter.doFilter(request, response, (req, res) -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(response.getHeader(SecurityHeadersFilter.X_CONTENT_TYPE_OPTIONS)).isEqualTo("nosniff");
        assertThat(response.getHeader(SecurityHeadersFilter.CORP_HEADER)).isEqualTo("same-origin");
    }
}
