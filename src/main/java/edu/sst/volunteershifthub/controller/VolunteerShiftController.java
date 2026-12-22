package edu.sst.volunteershifthub.controller;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;

import edu.sst.volunteershifthub.dto.*;
import edu.sst.volunteershifthub.security.Caller;
import edu.sst.volunteershifthub.service.VolunteerShiftService;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/listings")
public class VolunteerShiftController {
    private final VolunteerShiftService shifts;

    public VolunteerShiftController(VolunteerShiftService shifts) {
        this.shifts = shifts;
    }

    @PostMapping
    public ResponseEntity<VolunteerShiftResponse> create(@AuthenticationPrincipal Jwt principal,
                                                          @Valid @RequestBody VolunteerShiftCreateRequest request) {
        VolunteerShiftResponse created = shifts.create(Caller.from(principal), request);
        return ResponseEntity.created(URI.create("/api/listings/" + created.id())).body(created);
    }

    @GetMapping
    public List<VolunteerShiftResponse> findAll(@AuthenticationPrincipal Jwt principal) {
        return shifts.findAll(Caller.from(principal));
    }

    @GetMapping("/{id}")
    public VolunteerShiftResponse findById(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive long id) {
        return shifts.findById(Caller.from(principal), id);
    }

    @PutMapping("/{id}")
    public VolunteerShiftResponse replace(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive long id,
                                          @Valid @RequestBody VolunteerShiftReplaceRequest request) {
        return shifts.replace(Caller.from(principal), id, request);
    }

    @PatchMapping("/{id}")
    public VolunteerShiftResponse patch(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive long id,
                                        @Valid @RequestBody VolunteerShiftPatchRequest request) {
        return shifts.patch(Caller.from(principal), id, request);
    }

    @GetMapping("/search")
    public List<VolunteerShiftResponse> searchByTag(@AuthenticationPrincipal Jwt principal,
            @Parameter(description = "Complete cause tag, case-insensitive") @RequestParam String tag) {
        return shifts.searchByTag(Caller.from(principal), tag);
    }

    @GetMapping("/by-owner/{ownerId}")
    public List<VolunteerShiftResponse> findByOwnerId(@AuthenticationPrincipal Jwt principal,
                                                     @PathVariable @Positive long ownerId) {
        return shifts.findByOwnerId(Caller.from(principal), ownerId);
    }

    @GetMapping("/discover")
    public PageResponse<VolunteerShiftResponse> discover(@RequestParam(required = false) String tag,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return shifts.discover(tag, from, to, page, size);
    }

    @PostMapping("/{id}/cancel")
    public VolunteerShiftResponse cancel(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive long id) {
        return shifts.cancel(Caller.from(principal), id);
    }

    @PostMapping("/{id}/complete")
    public VolunteerShiftResponse complete(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive long id) {
        return shifts.complete(Caller.from(principal), id);
    }
}
