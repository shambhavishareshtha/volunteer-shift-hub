package edu.sst.volunteershifthub.dto;

import java.time.Instant;
import java.util.List;

public record OrganizerProfileResponse(long id, long accountId, String organizationName, String email,
                                       String mission, List<String> causeTags, Instant createdAt,
                                       Instant updatedAt) {}
