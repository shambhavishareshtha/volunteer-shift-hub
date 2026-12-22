package edu.sst.volunteershifthub.dto;

import java.time.Instant;

import edu.sst.volunteershifthub.entity.Signup;
import edu.sst.volunteershifthub.entity.VolunteerShift;

public record SignupResponse(long id, long shiftId, long eventId, String shiftTitle,
                             VolunteerShift.Status shiftStatus, Instant startsAt, Instant endsAt,
                             long volunteerId, String volunteerName, Signup.Status status,
                             Instant createdAt, Instant cancelledAt, Signup.CancellationReason cancellationReason) {}
