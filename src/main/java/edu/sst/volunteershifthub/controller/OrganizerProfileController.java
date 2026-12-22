package edu.sst.volunteershifthub.controller;

import java.net.URI;
import java.util.List;

import edu.sst.volunteershifthub.dto.*;
import edu.sst.volunteershifthub.security.Caller;
import edu.sst.volunteershifthub.service.OrganizerProfileService;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/profiles")
public class OrganizerProfileController {
    private final OrganizerProfileService profiles;

    public OrganizerProfileController(OrganizerProfileService profiles) {
        this.profiles = profiles;
    }

    @PostMapping
    public ResponseEntity<OrganizerProfileResponse> create(@AuthenticationPrincipal Jwt principal,
                                                           @Valid @RequestBody OrganizerProfileCreateRequest request) {
        OrganizerProfileResponse created = profiles.create(Caller.from(principal), request);
        return ResponseEntity.created(URI.create("/api/profiles/" + created.id())).body(created);
    }

    @GetMapping
    public List<OrganizerProfileResponse> findAll() {
        return profiles.findAll();
    }

    @GetMapping("/{id}")
    public OrganizerProfileResponse findById(@PathVariable @Positive long id) {
        return profiles.findById(id);
    }

    @PutMapping("/{id}")
    public OrganizerProfileResponse replace(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive long id,
                                            @Valid @RequestBody OrganizerProfileReplaceRequest request) {
        return profiles.replace(Caller.from(principal), id, request);
    }

    @PatchMapping("/{id}")
    public OrganizerProfileResponse patch(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive long id,
                                          @Valid @RequestBody OrganizerProfilePatchRequest request) {
        return profiles.patch(Caller.from(principal), id, request);
    }

    @GetMapping("/search")
    public List<OrganizerProfileResponse> searchByTag(
            @Parameter(description = "Complete cause tag, case-insensitive") @RequestParam String tag) {
        return profiles.searchByTag(tag);
    }
}
