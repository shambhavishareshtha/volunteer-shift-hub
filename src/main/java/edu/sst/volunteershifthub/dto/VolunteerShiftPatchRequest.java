package edu.sst.volunteershifthub.dto;

import java.util.List;
import java.time.Instant;

import jakarta.validation.constraints.*;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;

public class VolunteerShiftPatchRequest {
    @JsonProperty
    @JsonSetter(nulls = Nulls.FAIL)
    @Size(max = 150)
    private String title;

    @JsonProperty
    @JsonSetter(nulls = Nulls.FAIL)
    @Size(max = 2000)
    private String description;

    @JsonProperty
    @JsonSetter(nulls = Nulls.FAIL)
    @Size(max = 20)
    private List<@NotBlank @Size(max = 40) String> causeTags;

    @JsonProperty
    @JsonSetter(nulls = Nulls.FAIL)
    private Instant startsAt;

    @JsonProperty
    @JsonSetter(nulls = Nulls.FAIL)
    private Instant endsAt;

    @JsonProperty
    @JsonSetter(nulls = Nulls.FAIL)
    @Positive
    private Integer capacity;

    public String title() { return title; }
    public String description() { return description; }
    public List<@NotBlank @Size(max = 40) String> causeTags() { return causeTags; }
    public Instant startsAt() { return startsAt; }
    public Instant endsAt() { return endsAt; }
    public Integer capacity() { return capacity; }
}
