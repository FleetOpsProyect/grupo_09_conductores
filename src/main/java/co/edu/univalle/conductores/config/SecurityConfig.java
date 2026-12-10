package co.edu.univalle.conductores.config;

import co.edu.univalle.conductores.adapter.in.web.security.AuthenticationErrorHandler;
import co.edu.univalle.conductores.adapter.in.web.security.CognitoTokenValidator;
import co.edu.univalle.conductores.adapter.in.web.security.GatewayBearerTokenResolver;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Seguridad de las peticiones entrantes ({@code app.security.enabled}, activa por defecto).
 *
 * <p><b>Activa:</b> toda ruta de la API exige un JWT válido de nuestro pool de Cognito: ID token de una persona o
 * access token de un servicio (ver {@link CognitoTokenValidator}). Es un segundo candado detrás del authorizer de
 * API Gateway: protege aunque alguien llegue directo a la EC2. El servicio no repite los permisos por grupo o scope,
 * que siguen en el authorizer. Quedan abiertos Actuator (puerto de gestión), Swagger y {@code /error}.
 *
 * <p><b>Desactivada:</b> todo queda abierto, como antes, y se avisa en el log al arrancar. Solo para desarrollo.
 *
 * <p>En ambos casos: sin sesiones, sin CSRF (la API no usa cookies) y sin los encabezados de Spring Security,
 * porque {@code SecurityHeadersFilter} ya define los de la API.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ApiSecurityProperties.class)
public class SecurityConfig {

    static final String ENABLED_PROPERTY = "app.security.enabled";

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    /**
     * Configuración común de una API sin estado. CSRF se desactiva a propósito: solo protege credenciales que el
     * navegador envía solo (cookies, Basic), y esta API se autentica con el encabezado {@code Authorization}.
     *
     * @param http configurador de Spring Security
     * @return el mismo configurador
     */
    static HttpSecurity stateless(HttpSecurity http) {
        return http.csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .headers(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
    }

    /**
     * Validación desactivada ({@code SECURITY_ENABLED=false}).
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnBooleanProperty(name = ENABLED_PROPERTY, havingValue = false)
    static class Disabled {

        @Bean
        SecurityFilterChain openSecurityFilterChain(HttpSecurity http) {
            log.warn("Security DISABLED (SECURITY_ENABLED=false): requests are not checked for a Cognito token. "
                    + "Use it only for local development");
            return stateless(http).authorizeHttpRequests(requests -> requests.anyRequest().permitAll()).build();
        }
    }

    /**
     * Validación activa: JWT de Cognito.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnBooleanProperty(name = ENABLED_PROPERTY, matchIfMissing = true)
    static class Enabled {

        /** Tiempo máximo para descargar el JWKS de Cognito; si no responde, la petición recibe 503. */
        static final Duration JWKS_TIMEOUT = Duration.ofSeconds(3);

        /**
         * Decodificador del JWT. El JWKS se descarga con el primer token y queda en caché, así que el servicio
         * arranca aunque Cognito no responda.
         *
         * @param properties configuración de seguridad
         * @return decodificador con los validadores de emisor, vencimiento y app client
         */
        @Bean
        JwtDecoder cognitoJwtDecoder(ApiSecurityProperties properties) {
            SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
            requestFactory.setConnectTimeout(JWKS_TIMEOUT);
            requestFactory.setReadTimeout(JWKS_TIMEOUT);
            NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwkSetUri())
                    .jwsAlgorithm(SignatureAlgorithm.RS256)
                    .restOperations(new RestTemplate(requestFactory))
                    .build();
            decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                    JwtValidators.createDefaultWithIssuer(properties.issuerUri()),
                    new CognitoTokenValidator(properties.userClients(), properties.serviceClients())));
            return decoder;
        }

        @Bean
        AuthenticationErrorHandler authenticationErrorHandler(JsonMapper jsonMapper) {
            return new AuthenticationErrorHandler(jsonMapper);
        }

        /**
         * Actuator en el puerto de gestión: lo usan el healthcheck de Docker y Prometheus, sin token.
         *
         * @param http configurador de Spring Security
         * @return cadena abierta para los endpoints de Actuator
         */
        @Bean
        @Order(1)
        SecurityFilterChain actuatorSecurityFilterChain(HttpSecurity http) {
            return stateless(http).securityMatcher(EndpointRequest.toAnyEndpoint())
                    .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                    .build();
        }

        /**
         * API: JWT de Cognito obligatorio, salvo Swagger y {@code /error}.
         *
         * @param http         configurador de Spring Security
         * @param properties   configuración de seguridad
         * @param decoder      decodificador del JWT
         * @param errorHandler respuestas 401 y 503
         * @return cadena de la API
         */
        @Bean
        @Order(2)
        SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, ApiSecurityProperties properties,
                JwtDecoder decoder, AuthenticationErrorHandler errorHandler) {
            log.info("Security enabled: Cognito JWT with issuer {}, user app clients {} and service app clients {}",
                    properties.issuerUri(), properties.userClientIds(), properties.serviceClientIds());
            if (properties.serviceClientIds().isEmpty()) {
                log.warn("SECURITY_SERVICE_CLIENT_IDS is empty: service access tokens will be rejected with 401");
            }
            return stateless(http)
                    .authorizeHttpRequests(requests -> requests
                            .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs",
                                    "/v3/api-docs/**", "/error").permitAll()
                            .anyRequest().authenticated())
                    .oauth2ResourceServer(resourceServer -> resourceServer
                            .bearerTokenResolver(new GatewayBearerTokenResolver())
                            .authenticationEntryPoint(errorHandler)
                            .jwt(jwt -> jwt.decoder(decoder))
                            // By default an unreachable JWKS would surface as 500: the handler answers 503.
                            .withObjectPostProcessor(new ObjectPostProcessor<BearerTokenAuthenticationFilter>() {
                                @Override
                                public <O extends BearerTokenAuthenticationFilter> O postProcess(O filter) {
                                    filter.setAuthenticationFailureHandler(errorHandler);
                                    return filter;
                                }
                            }))
                    .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(errorHandler))
                    .build();
        }
    }
}
