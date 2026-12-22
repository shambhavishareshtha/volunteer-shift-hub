package edu.sst.volunteershifthub.dto;

import java.time.Instant;
import java.util.List;

import edu.sst.volunteershifthub.entity.VolunteerShift;

public record VolunteerShiftResponse(long id, long ownerId, long eventId, String title, String description,
                                     List<String> causeTags, Instant startsAt, Instant endsAt, int capacity,
                                     long remainingCapacity, VolunteerShift.Status status,
                                     Instant createdAt, Instant updatedAt) {}
