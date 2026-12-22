package edu.sst.volunteershifthub.service;

import java.time.Instant;

import edu.sst.volunteershifthub.entity.Event;
import edu.sst.volunteershifthub.entity.VolunteerShift;
import edu.sst.volunteershifthub.error.ApiException;

final class ShiftRules {
    private ShiftRules() {}

    static void validateSchedule(Instant startsAt, Instant endsAt, int capacity) {
        if (capacity < 1 || !endsAt.isAfter(startsAt)) {
            throw ApiException.badInput("capacity must be positive and endsAt must be after startsAt.");
        }
    }

    static void requireFutureStart(Instant startsAt, Instant now) {
        if (!startsAt.isAfter(now)) {
            throw ApiException.badInput("startsAt must be in the future.");
        }
    }

    static boolean isUpcomingPublished(VolunteerShift shift, Instant now) {
        return shift.getStatus() == VolunteerShift.Status.OPEN
                && shift.getStartsAt().isAfter(now)
                && shift.getEvent().getStatus() == Event.Status.PUBLISHED;
    }

    static void requireOpen(VolunteerShift shift) {
        if (shift.getStatus() != VolunteerShift.Status.OPEN) {
            throw ApiException.conflict("INVALID_SHIFT_STATE", "The shift is no longer open.");
        }
    }
}
