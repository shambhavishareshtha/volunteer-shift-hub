package edu.sst.volunteershifthub.dto;

import java.util.List;

import jakarta.validation.constraints.*;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;

public class OrganizerProfilePatchRequest {
    @JsonProperty
    @JsonSetter(nulls = Nulls.FAIL)
    @Size(max = 150)
    private String organizationName;

    @JsonProperty
    @JsonSetter(nulls = Nulls.FAIL)
    @Email @Size(max = 254)
    private String email;

    @JsonProperty
    @JsonSetter(nulls = Nulls.FAIL)
    @Size(max = 2000)
    private String mission;

    @JsonProperty
    @JsonSetter(nulls = Nulls.FAIL)
    @Size(max = 20)
    private List<@NotBlank @Size(max = 40) String> causeTags;

    public String organizationName() { return organizationName; }
    public String email() { return email; }
    public String mission() { return mission; }
    public List<@NotBlank @Size(max = 40) String> causeTags() { return causeTags; }
}
