package edu.sst.volunteershifthub.dto;

import java.util.List;

import jakarta.validation.constraints.*;

public record OrganizerProfileReplaceRequest(
        @NotBlank @Size(max = 150) String organizationName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 2000) String mission,
        @NotNull @Size(max = 20) List<@NotBlank @Size(max = 40) String> causeTags) {}
