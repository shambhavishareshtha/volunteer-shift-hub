package edu.sst.volunteershifthub.service;

import java.time.Instant;

import edu.sst.volunteershifthub.entity.Event;
import edu.sst.volunteershifthub.entity.VolunteerShift;
import edu.sst.volunteershifthub.error.ApiException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ShiftRulesTest {
    private static final Instant NOW = Instant.parse("2030-04-01T10:00:00Z");

    @Test
    void rejectsNonPositiveCapacityAndEndAtStart() {
        assertThatThrownBy(() -> ShiftRules.validateSchedule(NOW, NOW.plusSeconds(1), 0))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> ShiftRules.validateSchedule(NOW, NOW, 1))
                .isInstanceOf(ApiException.class);
        assertThatCode(() -> ShiftRules.validateSchedule(NOW, NOW.plusSeconds(1), 1))
                .doesNotThrowAnyException();
    }

    @Test
    void startMustBeStrictlyInTheFuture() {
        assertThatThrownBy(() -> ShiftRules.requireFutureStart(NOW, NOW)).isInstanceOf(ApiException.class);
        assertThatCode(() -> ShiftRules.requireFutureStart(NOW.plusNanos(1000), NOW)).doesNotThrowAnyException();
    }

    @Test
    void requiresPublicationAndOpenShiftBeforeStart() {
        VolunteerShift shift = mock(VolunteerShift.class);
        Event event = mock(Event.class);
        when(shift.getStatus()).thenReturn(VolunteerShift.Status.OPEN);
        when(shift.getStartsAt()).thenReturn(NOW.plusSeconds(1));
        when(shift.getEvent()).thenReturn(event);
        when(event.getStatus()).thenReturn(Event.Status.DRAFT, Event.Status.PUBLISHED);

        assertThat(ShiftRules.isUpcomingPublished(shift, NOW)).isFalse();
        assertThat(ShiftRules.isUpcomingPublished(shift, NOW)).isTrue();
        assertThat(ShiftRules.isUpcomingPublished(shift, NOW.plusSeconds(1))).isFalse();
        when(shift.getStatus()).thenReturn(VolunteerShift.Status.CANCELLED);
        assertThat(ShiftRules.isUpcomingPublished(shift, NOW)).isFalse();
    }
}
