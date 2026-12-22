package edu.sst.volunteershifthub.controller;

import java.net.URI;
import java.time.OffsetDateTime;

import edu.sst.volunteershifthub.dto.EventDtos.*;
import edu.sst.volunteershifthub.dto.PageResponse;
import edu.sst.volunteershifthub.security.Caller;
import edu.sst.volunteershifthub.service.EventService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/events")
public class EventController {
    private final EventService events;

    public EventController(EventService events) {
        this.events = events;
    }

    @PostMapping
    public ResponseEntity<Response> create(@AuthenticationPrincipal Jwt principal,
                                           @Valid @RequestBody SaveRequest request) {
        Response created = events.create(Caller.from(principal), request);
        return ResponseEntity.created(URI.create("/api/events/" + created.id())).body(created);
    }

    @GetMapping("/{id}")
    public Response findById(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive long id) {
        return events.findById(Caller.from(principal), id);
    }

    @PutMapping("/{id}")
    public Response replace(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive long id,
                            @Valid @RequestBody SaveRequest request) {
        return events.replace(Caller.from(principal), id, request);
    }

    @PostMapping("/{id}/publish")
    public Response publish(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive long id) {
        return events.publish(Caller.from(principal), id);
    }

    @GetMapping("/mine")
    public PageResponse<Response> mine(@AuthenticationPrincipal Jwt principal,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return events.mine(Caller.from(principal), page, size);
    }

    @GetMapping("/discover")
    public PageResponse<Response> discover(@RequestParam(required = false) String tag,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return events.discover(tag, from, to, page, size);
    }
}
