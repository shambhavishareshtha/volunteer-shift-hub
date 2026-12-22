package edu.sst.volunteershifthub.dto;

import java.util.List;
import java.time.Instant;

import jakarta.validation.constraints.*;

public record VolunteerShiftCreateRequest(
        @NotNull @Positive Long eventId,
        @NotBlank @Size(max = 150) String title,
        @NotBlank @Size(max = 2000) String description,
        @NotNull @Size(max = 20) List<@NotBlank @Size(max = 40) String> causeTags,
        @NotNull Instant startsAt,
        @NotNull Instant endsAt,
        @NotNull @Positive Integer capacity) {}
