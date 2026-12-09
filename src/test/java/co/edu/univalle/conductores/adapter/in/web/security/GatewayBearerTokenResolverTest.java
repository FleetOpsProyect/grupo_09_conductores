package co.edu.univalle.conductores.adapter.in.web.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

class GatewayBearerTokenResolverTest {

    private final GatewayBearerTokenResolver resolver = new GatewayBearerTokenResolver();

    @Test
    void readsTokenWithBearerPrefix() {
        assertThat(resolver.resolve(request("Bearer abc.def.ghi"))).isEqualTo("abc.def.ghi");
    }

    @Test
    void readsRawTokenLikeTheGatewayAuthorizer() {
        assertThat(resolver.resolve(request("abc.def.ghi"))).isEqualTo("abc.def.ghi");
    }

    @Test
    void returnsNullWithoutHeader() {
        assertThat(resolver.resolve(new MockHttpServletRequest())).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "   ", "Bearer ", "Bearer    " })
    void returnsNullForBlankValues(String header) {
        assertThat(resolver.resolve(request(header))).isNull();
    }

    private static MockHttpServletRequest request(String authorization) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", authorization);
        return request;
    }
}
