package co.edu.univalle.conductores.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class ApiSecurityPropertiesTest {

    private static final String ISSUER = "https://cognito-idp.us-east-1.amazonaws.com/us-east-1_pool";

    @Test
    void normalizesIssuerAndClientLists() {
        ApiSecurityProperties properties = new ApiSecurityProperties(true, " " + ISSUER + "// ",
                List.of(" user ", "", "user"), List.of("svc-a ", " ", "svc-b"));

        assertThat(properties.issuerUri()).isEqualTo(ISSUER);
        assertThat(properties.jwkSetUri()).isEqualTo(ISSUER + "/.well-known/jwks.json");
        assertThat(properties.userClientIds()).containsExactly("user");
        assertThat(properties.serviceClientIds()).containsExactly("svc-a", "svc-b");
        assertThat(properties.serviceClients()).containsExactlyInAnyOrder("svc-a", "svc-b");
    }

    @Test
    void enabledRequiresIssuer() {
        assertThatThrownBy(() -> new ApiSecurityProperties(true, " ", List.of("user"), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SECURITY_ISSUER_URI");
    }

    @Test
    void enabledRequiresHttpsIssuer() {
        assertThatThrownBy(() -> new ApiSecurityProperties(true, "http://issuer.example", List.of("user"), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("https");
    }

    @Test
    void enabledRequiresUserClient() {
        assertThatThrownBy(() -> new ApiSecurityProperties(true, ISSUER, List.of(" "), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SECURITY_USER_CLIENT_IDS");
    }

    @Test
    void enabledAllowsNoServiceClients() {
        assertThat(new ApiSecurityProperties(true, ISSUER, List.of("user"), null).serviceClientIds()).isEmpty();
    }

    @Test
    void disabledAcceptsEmptyConfiguration() {
        ApiSecurityProperties properties = new ApiSecurityProperties(false, null, null, null);

        assertThat(properties.issuerUri()).isNull();
        assertThat(properties.userClientIds()).isEmpty();
    }
}
