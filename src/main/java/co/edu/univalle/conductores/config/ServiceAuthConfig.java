package co.edu.univalle.conductores.config;

import co.edu.univalle.conductores.adapter.out.auth.ClientCredentialsTokenProvider;
import co.edu.univalle.conductores.adapter.out.auth.ServiceTokenClientInterceptor;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Configura el token de servicio que Conductores envía al llamar a otros microservicios por API Gateway.
 */
@Configuration
@EnableConfigurationProperties(ServiceAuthProperties.class)
public class ServiceAuthConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger(ServiceAuthConfig.class);

    /**
     * Crea el interceptor que agrega el token de servicio, o uno desactivado si no hay credencial.
     *
     * @param properties credencial de servicio y endpoint de Cognito
     * @param clock      reloj de la aplicación, para el vencimiento del token
     * @return interceptor para registrar en los {@link RestClient} salientes
     */
    @Bean
    public ServiceTokenClientInterceptor serviceTokenClientInterceptor(ServiceAuthProperties properties, Clock clock) {
        if (!properties.enabled()) {
            LOGGER.info("M2M_CLIENT_ID is empty: calls to other services are sent without a service token");
            return ServiceTokenClientInterceptor.disabled();
        }
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        Duration timeout = Duration.ofMillis(properties.timeoutMs());
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        RestClient cognito = RestClient.builder().requestFactory(requestFactory).build();
        return new ServiceTokenClientInterceptor(new ClientCredentialsTokenProvider(
                cognito, properties.tokenUrl(), properties.clientId(), properties.clientSecret(), clock));
    }
}
