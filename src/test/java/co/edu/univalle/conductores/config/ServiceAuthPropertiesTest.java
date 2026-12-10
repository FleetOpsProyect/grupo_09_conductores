package co.edu.univalle.conductores.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ServiceAuthPropertiesTest {

    private static final String TOKEN_URL = "https://example.auth.us-east-1.amazoncognito.com/oauth2/token";

    @Test
    void withoutClientIdServiceTokenIsDisabled() {
        assertThat(new ServiceAuthProperties("", "", "", 2000).enabled()).isFalse();
        assertThat(new ServiceAuthProperties(null, null, null, 2000).enabled()).isFalse();
    }

    @Test
    void completeCredentialEnablesServiceTokenAndTrimsValues() {
        ServiceAuthProperties props = new ServiceAuthProperties(" id ", "secret", TOKEN_URL, 2000);

        assertThat(props.enabled()).isTrue();
        assertThat(props.clientId()).isEqualTo("id");
    }

    @Test
    void clientIdWithoutSecretOrTokenUrlFailsAtStartup() {
        assertThatThrownBy(() -> new ServiceAuthProperties("id", "", TOKEN_URL, 2000))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("M2M_CLIENT_SECRET");
        assertThatThrownBy(() -> new ServiceAuthProperties("id", "secret", " ", 2000))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("M2M_TOKEN_URL");
    }

    @Test
    void timeoutMustBePositive() {
        assertThatThrownBy(() -> new ServiceAuthProperties(null, null, null, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("M2M_TOKEN_TIMEOUT_MS");
    }

    @Test
    void toStringDoesNotExposeTheSecret() {
        assertThat(new ServiceAuthProperties("id", "super-secret", TOKEN_URL, 2000).toString())
                .doesNotContain("super-secret")
                .contains("id");
    }
}
