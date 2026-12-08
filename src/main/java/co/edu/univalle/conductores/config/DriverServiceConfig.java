package co.edu.univalle.conductores.config;

import co.edu.univalle.conductores.application.port.in.GetDriver;
import co.edu.univalle.conductores.application.port.in.ListDriver;
import co.edu.univalle.conductores.application.port.in.ListValidDrivers;
import co.edu.univalle.conductores.application.port.in.ProcessDriverEvent;
import co.edu.univalle.conductores.application.port.in.RegisterDriver;
import co.edu.univalle.conductores.application.port.in.ReleaseMedicalBlock;
import co.edu.univalle.conductores.application.port.in.UpdateDriver;
import co.edu.univalle.conductores.application.port.out.ConsumerMetricsPort;
import co.edu.univalle.conductores.application.port.out.DocumentValidityPort;
import co.edu.univalle.conductores.application.port.out.DriverRepository;
import co.edu.univalle.conductores.application.port.out.EventMetricsPort;
import co.edu.univalle.conductores.application.port.out.EventPublisherPort;
import co.edu.univalle.conductores.application.port.out.OutboxRepositoryPort;
import co.edu.univalle.conductores.application.port.out.OutboxWakeUpPort;
import co.edu.univalle.conductores.application.port.out.ProcessedEventRepositoryPort;
import co.edu.univalle.conductores.application.service.GetDriverService;
import co.edu.univalle.conductores.application.service.ListDriverService;
import co.edu.univalle.conductores.application.service.ListValidDriversService;
import co.edu.univalle.conductores.application.service.OutboxPublisher;
import co.edu.univalle.conductores.application.service.OutboxWakeUpDriverRepository;
import co.edu.univalle.conductores.application.service.OutboxWakeUpProcessedEventRepository;
import co.edu.univalle.conductores.application.service.ProcessDriverEventService;
import co.edu.univalle.conductores.application.service.RegisterDriverService;
import co.edu.univalle.conductores.application.service.ReleaseMedicalBlockService;
import co.edu.univalle.conductores.application.service.UpdateDriverService;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Conecta los casos de uso de conductores con sus puertos.
 */
@Configuration
public class DriverServiceConfig {

    /**
     * Reloj en la zona horaria del proyecto (GMT-5).
     *
     * @return reloj del sistema en America/Bogota
     */
    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("America/Bogota"));
    }

    /**
     * Caso de uso de registro.
     *
     * @param repository   repositorio de conductores
     * @param outboxWakeUp aviso al publicador del outbox, si está activo
     * @param clock        reloj del proyecto
     * @return implementación de RegisterDriver
     */
    @Bean
    public RegisterDriver registerDriver(
            DriverRepository repository, ObjectProvider<OutboxWakeUpPort> outboxWakeUp, Clock clock) {
        return new RegisterDriverService(wakingUpOutbox(repository, outboxWakeUp), clock);
    }

    /**
     * Caso de uso de consulta por id.
     *
     * @param repository repositorio de conductores
     * @return implementación de GetDriver
     */
    @Bean
    public GetDriver getDriver(DriverRepository repository) {
        return new GetDriverService(repository);
    }

    /**
     * Caso de uso de listado.
     *
     * @param repository repositorio de conductores
     * @return implementación de ListDriver
     */
    @Bean
    public ListDriver listDriver(DriverRepository repository) {
        return new ListDriverService(repository);
    }

    /**
     * Caso de uso de listado de conductores con licencia vigente a una fecha (HU-07).
     *
     * @param repository           repositorio de conductores
     * @param documentValidityPort puerto de consulta a Documentación
     * @return implementación de ListValidDrivers
     */
    @Bean
    public ListValidDrivers listValidDrivers(
            DriverRepository repository, DocumentValidityPort documentValidityPort) {
        return new ListValidDriversService(repository, documentValidityPort);
    }

    /**
     * Caso de uso de actualización.
     *
     * @param repository   repositorio de conductores
     * @param outboxWakeUp aviso al publicador del outbox, si está activo
     * @param clock        reloj del proyecto
     * @return implementación de UpdateDriver
     */
    @Bean
    public UpdateDriver updateDriver(
            DriverRepository repository, ObjectProvider<OutboxWakeUpPort> outboxWakeUp, Clock clock) {
        return new UpdateDriverService(wakingUpOutbox(repository, outboxWakeUp), clock);
    }

    /**
     * Caso de uso de registro de alta médica.
     *
     * @param repository   repositorio de conductores
     * @param outboxWakeUp aviso al publicador del outbox, si está activo
     * @param clock        reloj del proyecto
     * @return implementación de ReleaseMedicalBlock
     */
    @Bean
    public ReleaseMedicalBlock releaseMedicalBlock(
            DriverRepository repository, ObjectProvider<OutboxWakeUpPort> outboxWakeUp, Clock clock) {
        return new ReleaseMedicalBlockService(wakingUpOutbox(repository, outboxWakeUp), clock);
    }

    /**
     * Creates the outbox publication service.
     *
     * @param outboxRepository repository for pending events
     * @param eventPublisher   SNS publication port
     * @return outbox publisher
     */
    @Bean
    public OutboxPublisher outboxPublisher(
            OutboxRepositoryPort outboxRepository,
            EventPublisherPort eventPublisher,
            EventMetricsPort eventMetrics) {
        return new OutboxPublisher(outboxRepository, eventPublisher, eventMetrics);
    }

    /**
     * Caso de uso para procesar eventos asíncronos de conductores.
     *
     * @param processedEventRepository repositorio que aplica cada evento una sola vez
     * @param consumerMetrics          métricas de consumo
     * @param outboxWakeUp             aviso al publicador del outbox, si está activo
     * @param clock                    reloj de la aplicación
     * @return implementación de ProcessDriverEvent
     */
    @Bean
    public ProcessDriverEvent processDriverEvent(
            ProcessedEventRepositoryPort processedEventRepository,
            ConsumerMetricsPort consumerMetrics,
            ObjectProvider<OutboxWakeUpPort> outboxWakeUp,
            Clock clock) {
        return new ProcessDriverEventService(
                new OutboxWakeUpProcessedEventRepository(processedEventRepository, lazy(outboxWakeUp)),
                consumerMetrics, clock);
    }

    private static DriverRepository wakingUpOutbox(
            DriverRepository repository, ObjectProvider<OutboxWakeUpPort> outboxWakeUp) {
        return new OutboxWakeUpDriverRepository(repository, lazy(outboxWakeUp));
    }

    /**
     * Resolves the publisher on each notice: it does not exist when {@code app.outbox.publisher-enabled}
     * is false, and then the notice does nothing.
     */
    private static OutboxWakeUpPort lazy(ObjectProvider<OutboxWakeUpPort> outboxWakeUp) {
        return () -> outboxWakeUp.ifAvailable(OutboxWakeUpPort::pendingEventsStored);
    }
}
