package co.edu.univalle.conductores.adapter.in.scheduling;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.conductores.application.service.OutboxPublisher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherSchedulerTest {

    private static final int BATCH_SIZE = 50;
    private static final long FALLBACK_MS = 60_000;

    @Mock
    private OutboxPublisher outboxPublisher;

    private MutableClock clock;
    private OutboxPublisherScheduler scheduler;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-01T10:00:00Z"));
        scheduler = new OutboxPublisherScheduler(outboxPublisher, BATCH_SIZE, FALLBACK_MS, clock);
    }

    @Test
    void publishesOnFirstCycleToDrainEventsLeftBeforeStartup() {
        scheduler.publishPendingEvents();

        verify(outboxPublisher).publishPending(BATCH_SIZE);
    }

    @Test
    void doesNotQueryFirestoreWithoutNoticeBeforeTheFallbackInterval() {
        scheduler.publishPendingEvents();
        clock.advance(Duration.ofMillis(FALLBACK_MS - 1));

        scheduler.publishPendingEvents();
        scheduler.publishPendingEvents();

        verify(outboxPublisher, times(1)).publishPending(BATCH_SIZE);
    }

    @Test
    void publishesRightAfterANoticeOfStoredEvents() {
        scheduler.publishPendingEvents();
        clock.advance(Duration.ofSeconds(1));

        scheduler.pendingEventsStored();
        scheduler.publishPendingEvents();

        verify(outboxPublisher, times(2)).publishPending(BATCH_SIZE);
    }

    @Test
    void aNoticeIsConsumedByASinglePublication() {
        scheduler.publishPendingEvents();
        scheduler.pendingEventsStored();

        scheduler.publishPendingEvents();
        scheduler.publishPendingEvents();

        verify(outboxPublisher, times(2)).publishPending(BATCH_SIZE);
    }

    @Test
    void publishesWhenTheFallbackIntervalElapses() {
        scheduler.publishPendingEvents();
        clock.advance(Duration.ofMillis(FALLBACK_MS));

        scheduler.publishPendingEvents();

        verify(outboxPublisher, times(2)).publishPending(BATCH_SIZE);
    }

    @Test
    void publishesAgainRightAwayWhenMoreEventsMayBePending() {
        when(outboxPublisher.publishPending(BATCH_SIZE)).thenReturn(true, false);

        scheduler.publishPendingEvents();
        scheduler.publishPendingEvents();
        scheduler.publishPendingEvents();

        verify(outboxPublisher, times(2)).publishPending(BATCH_SIZE);
    }

    @Test
    void doesNotRepeatImmediatelyWhenNoMoreEventsArePendingOrPublicationFails() {
        when(outboxPublisher.publishPending(BATCH_SIZE)).thenReturn(false);

        scheduler.publishPendingEvents();
        scheduler.publishPendingEvents();

        verify(outboxPublisher, times(1)).publishPending(BATCH_SIZE);
    }

    @Test
    void noticeWithoutCycleDoesNotPublish() {
        scheduler.pendingEventsStored();

        verify(outboxPublisher, never()).publishPending(BATCH_SIZE);
    }

    private static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
