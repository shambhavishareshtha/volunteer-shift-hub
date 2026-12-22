package edu.sst.volunteershifthub.dto;

import java.time.Instant;
import java.util.List;

import edu.sst.volunteershifthub.entity.Event;
import jakarta.validation.constraints.*;

public final class EventDtos {
    private EventDtos() {}

    public record SaveRequest(@NotBlank @Size(max = 150) String title,
                              @NotBlank @Size(max = 2000) String description,
                              @NotBlank @Size(max = 300) String location,
                              @NotNull @Size(max = 20) List<@NotBlank @Size(max = 40) String> causeTags) {}
    public record Response(long id, long ownerId, String title, String description, String location,
                           List<String> causeTags, Event.Status status, Instant createdAt, Instant updatedAt) {}
}
