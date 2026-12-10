package co.edu.univalle.conductores.adapter.in.web.security;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Acepta los dos tipos de token que aceptan el authorizer de API Gateway y este servicio.
 *
 * <ul>
 *   <li>ID token ({@code token_use=id}) de una persona: su app client va en {@code aud}.</li>
 *   <li>Access token ({@code token_use=access}) de un servicio ({@code client_credentials}): su app client va en
 *       {@code client_id}.</li>
 * </ul>
 *
 * <p>La firma, el vencimiento y el emisor los validan los validadores estándar de Spring Security.
 */
public final class CognitoTokenValidator implements OAuth2TokenValidator<Jwt> {

    private final Set<String> userClients;
    private final Set<String> serviceClients;

    /**
     * Crea el validador.
     *
     * @param userClients    app clients aceptados en el {@code aud} de los ID tokens
     * @param serviceClients app clients aceptados en el {@code client_id} de los access tokens
     */
    public CognitoTokenValidator(Set<String> userClients, Set<String> serviceClients) {
        this.userClients = Set.copyOf(userClients);
        this.serviceClients = Set.copyOf(serviceClients);
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        String tokenUse = jwt.getClaimAsString("token_use");
        // The sets are immutable and reject contains(null): a missing claim must be a 401, not a 500.
        if ("id".equals(tokenUse)) {
            List<String> audience = jwt.getAudience();
            boolean known = audience != null
                    && audience.stream().filter(Objects::nonNull).anyMatch(userClients::contains);
            return known ? OAuth2TokenValidatorResult.success() : failure("ID token of an unknown app client");
        }
        if ("access".equals(tokenUse)) {
            String clientId = jwt.getClaimAsString("client_id");
            return clientId != null && serviceClients.contains(clientId)
                    ? OAuth2TokenValidatorResult.success()
                    : failure("access token of an app client not registered for services");
        }
        return failure("unexpected token_use: " + tokenUse);
    }

    private static OAuth2TokenValidatorResult failure(String description) {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, description, null));
    }
}
