package co.edu.univalle.conductores.adapter.in.web.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

class CognitoTokenValidatorTest {

    private static final String USER_CLIENT = "user-client";
    private static final String SERVICE_CLIENT = "svc-asignaciones";

    private final CognitoTokenValidator validator =
            new CognitoTokenValidator(Set.of(USER_CLIENT), Set.of(SERVICE_CLIENT));

    @Test
    void acceptsIdTokenOfAKnownUserClient() {
        assertThat(validator.validate(idToken(List.of(USER_CLIENT))).hasErrors()).isFalse();
    }

    @Test
    void rejectsIdTokenOfAnUnknownClient() {
        assertRejected(validator.validate(idToken(List.of("other-client"))));
    }

    @Test
    void rejectsIdTokenSignedForAServiceClient() {
        assertRejected(validator.validate(idToken(List.of(SERVICE_CLIENT))));
    }

    @Test
    void acceptsAccessTokenOfARegisteredServiceClient() {
        assertThat(validator.validate(accessToken(SERVICE_CLIENT)).hasErrors()).isFalse();
    }

    @Test
    void rejectsAccessTokenOfAnUnregisteredClient() {
        assertRejected(validator.validate(accessToken("svc-unknown")));
    }

    @Test
    void rejectsAccessTokenOfTheUserClient() {
        // A person's access token has client_id = the user app client: only ID tokens are accepted for people.
        assertRejected(validator.validate(accessToken(USER_CLIENT)));
    }

    @Test
    void rejectsAccessTokenWithoutClientId() {
        assertRejected(validator.validate(jwt().claim("token_use", "access").build()));
    }

    @Test
    void rejectsTokenWithoutTokenUse() {
        assertRejected(validator.validate(jwt().audience(List.of(USER_CLIENT)).build()));
    }

    @Test
    void rejectsTokenWithUnexpectedTokenUse() {
        assertRejected(validator.validate(jwt().claim("token_use", "refresh").audience(List.of(USER_CLIENT))
                .build()));
    }

    @Test
    void rejectsServiceTokensWhenNoServiceClientIsRegistered() {
        CognitoTokenValidator usersOnly = new CognitoTokenValidator(Set.of(USER_CLIENT), Set.of());

        assertRejected(usersOnly.validate(accessToken(SERVICE_CLIENT)));
        assertThat(usersOnly.validate(idToken(List.of(USER_CLIENT))).hasErrors()).isFalse();
    }

    private static Jwt idToken(List<String> audience) {
        return jwt().claim("token_use", "id").audience(audience).build();
    }

    private static Jwt accessToken(String clientId) {
        return jwt().claim("token_use", "access").claim("client_id", clientId).build();
    }

    private static Jwt.Builder jwt() {
        Instant now = Instant.now();
        return Jwt.withTokenValue("token").header("alg", "RS256").subject("subject")
                .issuedAt(now).expiresAt(now.plusSeconds(3600));
    }

    private static void assertRejected(OAuth2TokenValidatorResult result) {
        assertThat(result.hasErrors()).isTrue();
        assertThat(result.getErrors()).allSatisfy(error -> assertThat(error.getErrorCode()).isEqualTo("invalid_token"));
    }
}
